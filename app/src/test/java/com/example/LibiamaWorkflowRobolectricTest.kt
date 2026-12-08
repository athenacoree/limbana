package com.example

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AudioClipEntity
import com.example.data.db.LibiamaDatabase
import com.example.data.db.PendingDeviceMessageEntity
import com.example.data.db.ResidentEntity
import com.example.data.db.VisitEpisodeEntity
import com.example.data.model.AudioClipCategory
import com.example.data.model.AudioSelectionMode
import com.example.data.model.AudioSituation
import com.example.data.model.AutomationTrigger
import com.example.data.model.AvailabilityStatus
import com.example.data.model.DeliveryState
import com.example.data.model.NotificationOrigin
import com.example.data.model.NotificationPriority
import com.example.data.model.ReceptionEpisodeState
import com.example.data.model.VisitorIntent
import com.example.data.preferences.HubPreferencesRepository
import com.example.data.repository.LibiamaRepository
import com.example.service.AudioCaptureCoordinator
import com.example.service.AudioKnockMonitor
import com.example.service.AudioLibraryEngine
import com.example.service.DeviceCapabilityProfiler
import com.example.service.EmbeddedVoskAsrEngine
import com.example.service.KnockEvent
import com.example.service.NotificationHelper
import com.example.service.ReceptionHostBridge
import com.example.service.ReceptionStateMachine
import com.example.service.SpeakerProfileEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 33, 35])
class LibiamaWorkflowRobolectricTest {

  private lateinit var context: Context
  private lateinit var db: LibiamaDatabase
  private lateinit var prefs: HubPreferencesRepository
  private lateinit var repo: LibiamaRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, LibiamaDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    prefs = HubPreferencesRepository(context)
    repo = LibiamaRepository(db, prefs)
  }

  @After
  fun tearDown() {
    shadowOf(Looper.getMainLooper()).idle()
    db.close()
  }

  @Test
  fun notificationHelper_createsAll6ChannelsAndPersistsWhenSystemBlocked() = runBlocking {
    NotificationHelper.createChannels(context)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val ids = listOf(
        NotificationHelper.CHANNEL_HUB,
        NotificationHelper.CHANNEL_CALLS,
        NotificationHelper.CHANNEL_VISITS,
        NotificationHelper.CHANNEL_MAILBOX,
        NotificationHelper.CHANNEL_REMINDERS,
        NotificationHelper.CHANNEL_SYSTEM
      )
      ids.forEach { id ->
        assertNotNull("Missing Android notification channel: $id", nm.getNotificationChannel(id))
      }
    }

    // Even if POST_NOTIFICATIONS or channel posting is blocked, Room internal tray MUST persist the alert
    val saved = NotificationHelper.dispatchUnified(
      context = context,
      repository = repo,
      origin = NotificationOrigin.RECEPCION,
      priority = NotificationPriority.ALTA,
      title = "Visita para Marta",
      body = "Visitante en puerta",
      sensitiveBody = "Traigo un paquete para Marta",
      episodeId = "ep_test_1",
      hideDetailsOnLockscreen = true
    )

    val tray = repo.internalNotifications.first()
    assertEquals(1, tray.size)
    assertEquals(saved.eventUuid, tray.first().eventUuid)
    assertEquals("Visita para Marta", tray.first().title)

    repo.markNotificationHandled(saved.id)
    val after = repo.getInternalNotificationById(saved.id)
    assertTrue(after!!.isHandled)
    assertTrue(after.isRead)
    assertEquals(DeliveryState.ATENDIDO, after.deliveryState)
  }

  @Test
  fun receptionStateMachine_automatedVisitFlowClusteringMissingHumanAndConsentGate() = runBlocking {
    val knockMonitor = AudioKnockMonitor()
    val capture = AudioCaptureCoordinator(context, knockMonitor)
    val audioEngine = AudioLibraryEngine(context)
    val asrEngine = EmbeddedVoskAsrEngine(context, capture)
    val speakerEngine = SpeakerProfileEngine(capture)

    // Create a human recording file on disk for SALUDO_INICIAL and ENTREGA_PAQUETE
    val dummyHumanFile = File(context.filesDir, "human_saludo_test.m4a").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
    repo.saveAudioClip(
      AudioClipEntity(
        title = "Mi saludo real",
        category = AudioClipCategory.SALUDOS,
        situation = AudioSituation.SALUDO_INICIAL,
        filePath = dummyHumanFile.absolutePath,
        isHumanRecording = true,
        durationSeconds = 2
      )
    )
    repo.saveResident(
      ResidentEntity(
        id = 1L,
        name = "Marta López",
        roleLabel = "Mamá",
        phoneNumber = "+5355551111",
        availability = AvailabilityStatus.DISPONIBLE,
        scheduleStartHour = 0,
        scheduleStartMinute = 0,
        scheduleEndHour = 23,
        scheduleEndMinute = 59
      )
    )

    var notifiedCount = 0
    val bridge = object : ReceptionHostBridge {
      override suspend fun dispatchEpisodeNotification(
        origin: NotificationOrigin,
        priority: NotificationPriority,
        title: String,
        body: String,
        sensitiveBody: String,
        targetResident: ResidentEntity?,
        episodeId: String,
        startInternalCallIfOnline: Boolean
      ): DeliveryState {
        notifiedCount++
        return DeliveryState.ENVIADO_LAN
      }

      override suspend fun onEpisodeAutomationEvent(trigger: AutomationTrigger, episode: VisitEpisodeEntity) {}
      override fun hasWifiConnectivity(): Boolean = true
      override fun isHubBusyWithCall(): Boolean = false
    }

    val machine = ReceptionStateMachine(repo, prefs, audioEngine, asrEngine, speakerEngine, bridge)

    // 1. Trigger knock -> creates episode & plays human greeting
    machine.onKnockTriggered(this, KnockEvent(peakLevel = 0.7f, crestFactor = 4.2f, knockCount = 1))
    val ep1 = machine.currentEpisode.value
    assertNotNull(ep1)
    assertEquals(ReceptionEpisodeState.GREETING_PLAYING, ep1!!.state)
    assertEquals("Mi saludo real", ep1.playedClipTitle)

    // 2. Subsequent knock while active MUST cluster instead of resetting
    machine.onKnockTriggered(this, KnockEvent(peakLevel = 0.8f, crestFactor = 4.5f, knockCount = 2))
    assertEquals(ep1.episodeId, machine.currentEpisode.value!!.episodeId)
    assertEquals(3, machine.currentEpisode.value!!.knockCount)

    // 3. Submit utterance for package delivery -> must resolve Marta, auto-notify, and auto-create mailbox entry without manual input
    machine.submitManualVisitorTranscript(this, "Hola, soy Luis y traigo un paquete para Marta")
    val epAfter = machine.currentEpisode.value!!
    assertEquals("Luis", epAfter.visitorName)
    assertEquals(VisitorIntent.ENTREGA_PAQUETE, epAfter.detectedIntent)
    assertEquals(1L, epAfter.requestedResidentId)
    assertTrue(notifiedCount >= 1)

    // Missing human recording for ENTREGA_PAQUETE must flag missingHumanSituation instead of playing tones or TTS
    assertEquals(AudioSituation.ENTREGA_PAQUETE, machine.missingHumanSituation.value)

    val mailbox = repo.visitorMessages.first()
    assertEquals(1, mailbox.size)
    assertEquals("Luis", mailbox.first().visitorName)
    assertFalse("Audio consent must remain false without explicit visitor approval", mailbox.first().recordingConsentGiven)
    assertEquals(null, mailbox.first().audioFilePath)

    // 4. Consent gate opens and closes safely
    machine.requestVisitorAudioConsent(epAfter.episodeId)
    assertEquals(epAfter.episodeId, machine.awaitingAudioConsentEpisodeId.value)
    machine.cancelAudioConsent(epAfter.episodeId)
    assertEquals(null, machine.awaitingAudioConsentEpisodeId.value)

    machine.markEpisodeAttended(epAfter.episodeId)
    assertEquals(ReceptionEpisodeState.VISIT_COMPLETED, machine.currentEpisode.value!!.state)
  }

  @Test
  fun audioLibrary_neverSubstitutesTonesForSpokenSituationsAndSupportsPendingRetryExpiry() = runBlocking {
    // Seed ONLY non-human ringtone
    repo.initializeSystemAssetsIfNeeded()

    // Resolving a spoken reception situation MUST return null when no human recording exists (zero tone/TTS fallback)
    val spoken = repo.resolveSpokenHumanAudio(AudioSituation.SALUDO_INICIAL, AudioSelectionMode.RANDOM)
    assertEquals(null, spoken)

    // Pending LAN messages retry cap & expiry
    val expiredId = repo.enqueuePendingMessage(
      PendingDeviceMessageEntity(
        messageUuid = "u1",
        episodeId = "ep1",
        targetDeviceName = "Redmi A2",
        targetIp = "192.168.1.50",
        targetPort = 48921,
        packetType = "ALERT",
        title = "Viejo",
        body = "Mensaje expirado",
        expiresAtMillis = System.currentTimeMillis() - 1000L
      )
    )
    val activeId = repo.enqueuePendingMessage(
      PendingDeviceMessageEntity(
        messageUuid = "u2",
        episodeId = "ep2",
        targetDeviceName = "Redmi 10A",
        targetIp = "192.168.1.51",
        targetPort = 48921,
        packetType = "ALERT",
        title = "Actual",
        body = "Mensaje vigente",
        expiresAtMillis = System.currentTimeMillis() + 60_000L
      )
    )
    assertTrue(expiredId > 0L && activeId > 0L)
    val activeOnly = repo.getPendingMessagesOnce()
    assertEquals(1, activeOnly.size)
    assertEquals("Actual", activeOnly.first().title)

    // Vosk RAM safety check on disk absence
    val (canLoad, msg) = DeviceCapabilityProfiler.canLoadVoskSafely(context)
    assertFalse(canLoad)
    assertTrue(msg.contains("Vosk", ignoreCase = true) || msg.contains("RAM", ignoreCase = true))
  }

  @Test
  fun alwaysListeningDefaultsAndSpeechTriggerRespondAndSuppressSelfPlayback() = runBlocking {
    val defaultSettings = prefs.getOnce()
    assertTrue("Always-listening must be enabled by default", defaultSettings.knockMonitoringEnabled)
    assertTrue(defaultSettings.voiceRecognitionEnabled)
    assertTrue(defaultSettings.receptionListenTimeoutSeconds >= 5)

    val knockMonitor = AudioKnockMonitor()
    knockMonitor.setMonitoringActive(true)
    knockMonitor.updateCooldownSeconds(3)

    // Synthesize ~180 Hz speech-like sine wave at audible amplitude
    val frame = ShortArray(640) { idx ->
      val angle = 2.0 * Math.PI * 180.0 * idx / 16000.0
      (Math.sin(angle) * 6500.0).toInt().toShort()
    }

    // While suppressed (playback active), speech onset trigger MUST NOT emit events
    val receivedSuppressed = mutableListOf<com.example.service.SpeechOnsetEvent>()
    val supCollectJob = launch(Dispatchers.Unconfined) {
      knockMonitor.speechOnsetEvents.collect { receivedSuppressed.add(it) }
    }
    knockMonitor.setTriggerSuppression(true)
    repeat(6) { knockMonitor.processAudioFrame(frame, frame.size, 16000) }
    assertTrue("No speech onset event may fire while suppressed", receivedSuppressed.isEmpty())
    supCollectJob.cancel()

    // Once released, clear suppression and verify speech VAD triggers
    knockMonitor.setTriggerSuppression(false, tailGuardMs = 0L)
    val received = mutableListOf<com.example.service.SpeechOnsetEvent>()
    val collectJob = launch(Dispatchers.Unconfined) {
      knockMonitor.speechOnsetEvents.collect { received.add(it) }
    }
    repeat(5) { knockMonitor.processAudioFrame(frame, frame.size, 16000) }
    assertTrue(knockMonitor.vadActive.value)
    assertEquals(1, received.size)
    collectJob.cancel()

    val capture = AudioCaptureCoordinator(context, knockMonitor)
    val audioEngine = AudioLibraryEngine(context)
    val asrEngine = EmbeddedVoskAsrEngine(context, capture)
    val speakerEngine = SpeakerProfileEngine(capture)
    val bridge = object : ReceptionHostBridge {
      override suspend fun dispatchEpisodeNotification(
        origin: NotificationOrigin,
        priority: NotificationPriority,
        title: String,
        body: String,
        sensitiveBody: String,
        targetResident: ResidentEntity?,
        episodeId: String,
        startInternalCallIfOnline: Boolean
      ): DeliveryState = DeliveryState.ENVIADO_LAN
      override suspend fun onEpisodeAutomationEvent(trigger: AutomationTrigger, episode: VisitEpisodeEntity) {}
      override fun hasWifiConnectivity(): Boolean = true
      override fun isHubBusyWithCall(): Boolean = false
    }

    val machine = ReceptionStateMachine(repo, prefs, audioEngine, asrEngine, speakerEngine, bridge)
    machine.onSpeechTriggered(this, received.first())
    val ep = machine.currentEpisode.value
    assertNotNull(ep)
    assertNotNull(machine.lastResponseConfirmation.value)
    assertTrue(machine.lastResponseConfirmation.value!!.contains("Escuchando", ignoreCase = true))
    machine.cancelActiveEpisode(ep!!.episodeId)
  }
}
