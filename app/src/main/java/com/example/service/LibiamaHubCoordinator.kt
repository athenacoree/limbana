package com.example.service

import android.content.Context
import android.util.Base64
import com.example.data.db.AudioClipEntity
import com.example.data.db.PendingDeviceMessageEntity
import com.example.data.db.ResidentEntity
import com.example.data.db.VisitEpisodeEntity
import com.example.data.model.AudioOutputRoute
import com.example.data.model.AudioSituation
import com.example.data.model.AutomationAction
import com.example.data.model.AutomationTrigger
import com.example.data.model.AvailabilityStatus
import com.example.data.model.DeliveryState
import com.example.data.model.DeviceRole
import com.example.data.model.EventCategory
import com.example.data.model.EventSeverity
import com.example.data.model.HomeMode
import com.example.data.model.NotificationOrigin
import com.example.data.model.NotificationPriority
import com.example.data.model.PresenceState
import com.example.data.model.SmsActionType
import com.example.data.preferences.HubPreferencesRepository
import com.example.data.repository.LibiamaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Collections
import java.util.UUID

class LibiamaHubCoordinator(
  private val context: Context,
  val repository: LibiamaRepository,
  val prefs: HubPreferencesRepository,
  val capabilities: DeviceCapabilities,
  val security: SecurityAuthManager,
  val knockMonitor: AudioKnockMonitor,
  val captureCoordinator: AudioCaptureCoordinator,
  val asrEngine: EmbeddedVoskAsrEngine,
  val voiceEngine: VoicePhraseEngine,
  val speakerEngine: SpeakerProfileEngine,
  val audioEngine: AudioLibraryEngine,
  val wifiMesh: LocalWifiMeshManager,
  val bluetoothManager: BluetoothHubManager,
  val blePresence: BluetoothLePresenceManager,
  val telephony: TelephonySmsController,
  val callManager: LibiamaCallManager
) : ReceptionHostBridge {

  val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  val receptionMachine: ReceptionStateMachine = ReceptionStateMachine(
    repository = repository,
    prefs = prefs,
    audioEngine = audioEngine,
    asrEngine = asrEngine,
    speakerEngine = speakerEngine,
    hostBridge = this
  )

  private val _hubServiceRunning = MutableStateFlow(false)
  val hubServiceRunning: StateFlow<Boolean> = _hubServiceRunning.asStateFlow()

  private val _lastBannerAlert = MutableStateFlow<String?>(null)
  val lastBannerAlert: StateFlow<String?> = _lastBannerAlert.asStateFlow()

  private val _lastRecognizedMatch = MutableStateFlow<PhraseMatchResult?>(null)
  val lastRecognizedMatch: StateFlow<PhraseMatchResult?> = _lastRecognizedMatch.asStateFlow()

  private val _lastSpeakerMatch = MutableStateFlow<SpeakerMatchResult?>(null)
  val lastSpeakerMatch: StateFlow<SpeakerMatchResult?> = _lastSpeakerMatch.asStateFlow()

  private val firedAutomationKeys = Collections.synchronizedSet(LinkedHashSet<String>())
  private var collectorsStarted = false
  private var reminderJob: Job? = null

  fun initialize() {
    if (collectorsStarted) return
    collectorsStarted = true

    callManager.attachWatchdogs(coordinatorScope)
    LibiamaTelecomBridge.ensurePhoneAccountRegistered(context)

    coordinatorScope.launch(Dispatchers.IO) {
      repository.initializeSystemAssetsIfNeeded()
      val token = prefs.ensureAuthToken()
      val settings = prefs.getOnce()
      knockMonitor.updateSensitivity(settings.knockSensitivity)
      knockMonitor.updateCooldownSeconds(settings.knockCooldownSeconds)
      audioEngine.applyAudioRoute(settings.audioOutputRoute)
      if (settings.knockMonitoringEnabled && captureCoordinator.hasRecordPermission()) {
        captureCoordinator.startMonitoring(coordinatorScope)
      }
      wifiMesh.startMesh(
        scope = coordinatorScope,
        nodeName = settings.nodeName,
        isHub = settings.deviceRole == DeviceRole.HUB_J4,
        preferredPort = settings.localPort,
        homeToken = token,
        udpPort = settings.udpAudioPort,
        ramMb = capabilities.totalRamMb,
        supportsVosk = DeviceCapabilityProfiler.isVoskModelValidOnDisk(context)
      )
      bluetoothManager.refreshPairedDevices()
      bluetoothManager.startRfcommServer(coordinatorScope)
    }

    // Suppress self-triggering whenever LIBIAMA is playing back audio or capturing ASR
    coordinatorScope.launch {
      audioEngine.isPlaying.collect { playing ->
        captureCoordinator.setTriggerSuppression(playing || asrEngine.isListening.value, tailGuardMs = 1200L)
      }
    }

    coordinatorScope.launch {
      knockMonitor.knockEvents.collect { event ->
        _lastBannerAlert.value = "Golpe detectado en recepción (${event.knockCount}x)"
        receptionMachine.onKnockTriggered(coordinatorScope, event)
      }
    }

    coordinatorScope.launch {
      knockMonitor.speechOnsetEvents.collect { event ->
        if (!audioEngine.isPlaying.value && !asrEngine.isListening.value) {
          _lastBannerAlert.value = "Voz captada — escuchando tu petición..."
          receptionMachine.onSpeechTriggered(coordinatorScope, event)
        }
      }
    }

    coordinatorScope.launch {
      wifiMesh.rejectedPackets.collect { reason ->
        repository.logEvent(EventCategory.SISTEMA, EventSeverity.SEGURIDAD, "Paquete LAN bloqueado", reason)
      }
    }

    coordinatorScope.launch {
      wifiMesh.discoveredPeers.collect { peer ->
        // NSD announcements are unauthenticated hints only. Do not persist them as
        // online devices, reconcile owner presence, or send queued private messages.
        if (!peer.authenticated) return@collect
        repository.upsertDiscoveredDevice(
          name = peer.senderName,
          model = peer.senderModel,
          androidVer = peer.androidVersion,
          ramMb = peer.ramMb,
          transport = "WIFI_LOCAL",
          ipAddress = peer.senderIp,
          port = peer.senderPort,
          udpAudioPort = peer.udpAudioPort,
          isHub = peer.isHub,
          isAuthorized = true,
          signalStrength = 90,
          batteryPercent = peer.batteryPercent,
          isCharging = peer.isCharging,
          supportsVoskOffline = peer.supportsVoskOffline
        )
        reconcilePresenceFromDevice(peer.senderName, peer.senderIp, PresenceState.EN_CASA_WIFI, 92)
        flushPendingMessagesFor(peer.senderIp, peer.senderPort)
      }
    }

    coordinatorScope.launch {
      wifiMesh.incomingPackets.collect { packet ->
        handleIncomingMeshPacket(packet)
      }
    }

    coordinatorScope.launch {
      bluetoothManager.incomingBtMessages.collect { (sender, body) ->
        val settings = prefs.getOnce()
        repository.logEvent(EventCategory.RED_LOCAL, EventSeverity.INFO, "Mensaje Bluetooth de $sender", body)
        _lastBannerAlert.value = "Bluetooth ($sender): $body"
        NotificationHelper.dispatchUnified(
          context = context,
          repository = repository,
          origin = NotificationOrigin.BLUETOOTH,
          priority = NotificationPriority.NORMAL,
          title = "LIBIAMA Bluetooth — $sender",
          body = body,
          targetDeviceName = sender,
          targetRoute = "actividad",
          hideDetailsOnLockscreen = settings.lockScreenPrivacyHideDetails
        )
      }
    }

    coordinatorScope.launch {
      bluetoothManager.nearbyDiscovered.collect { peers ->
        peers.forEach { bt ->
          repository.upsertDiscoveredDevice(
            name = bt.name,
            transport = "BLUETOOTH",
            btAddress = bt.address,
            signalStrength = (100 + bt.rssi).coerceIn(20, 99)
          )
          reconcilePresenceFromDevice(bt.name, bt.address, PresenceState.CERCA_BLUETOOTH, (100 + bt.rssi).coerceIn(50, 95))
        }
      }
    }

    startReminderAndScheduleLoop()
  }

  /**
   * Called from foreground UI after startup or permission grant so continuous listening
   * and the background foreground service activate automatically without manual switches.
   */
  fun ensureAutoListeningActive(allowForegroundServiceStart: Boolean = true) {
    coordinatorScope.launch {
      val settings = prefs.getOnce()
      knockMonitor.updateSensitivity(settings.knockSensitivity)
      knockMonitor.updateCooldownSeconds(settings.knockCooldownSeconds)
      if (settings.knockMonitoringEnabled && captureCoordinator.hasRecordPermission()) {
        captureCoordinator.startMonitoring(coordinatorScope)
        if (allowForegroundServiceStart && !_hubServiceRunning.value) {
          LibiamaHubService.start(context)
        }
      }
    }
  }

  fun setHubServiceState(running: Boolean) {
    _hubServiceRunning.value = running
  }

  fun clearBannerAlert() {
    _lastBannerAlert.value = null
  }

  fun onTrimMemory(level: Int) {
    asrEngine.onTrimMemory(level)
  }

  fun respondQuicklyToEpisode(episodeId: String, situation: AudioSituation) {
    coordinatorScope.launch {
      receptionMachine.respondWithSituation(episodeId, situation)
    }
  }

  override fun hasWifiConnectivity(): Boolean = wifiMesh.hasWifiLanIp()

  override fun isHubBusyWithCall(): Boolean = callManager.activeCall.value != null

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
    val settings = prefs.getOnce()
    val savedNotif = NotificationHelper.dispatchUnified(
      context = context,
      repository = repository,
      origin = origin,
      priority = priority,
      title = title,
      body = body,
      sensitiveBody = sensitiveBody,
      targetResidentId = targetResident?.id,
      targetDeviceName = targetResident?.linkedDeviceName.orEmpty(),
      episodeId = episodeId,
      targetRoute = "recepcion",
      hideDetailsOnLockscreen = settings.lockScreenPrivacyHideDetails
    )
    _lastBannerAlert.value = title

    // Deliver via LAN or queue for target resident device (or all authorized companion devices)
    val devices = repository.getAllDevicesOnce().filter { !it.isHub && it.isAuthorized }
    val matchingDevices = if (targetResident != null &&
      (targetResident.linkedDeviceName.isNotBlank() || targetResident.linkedDeviceAddress.isNotBlank())
    ) {
      devices.filter {
        (targetResident.linkedDeviceName.isNotBlank() && it.deviceName.contains(targetResident.linkedDeviceName, ignoreCase = true)) ||
          (targetResident.linkedDeviceAddress.isNotBlank() && it.ipAddress == targetResident.linkedDeviceAddress)
      }.ifEmpty { devices }
    } else {
      devices
    }

    var sentCount = 0
    for (dev in matchingDevices) {
      if (dev.ipAddress.isNotBlank() && dev.port > 0) {
        val ok = wifiMesh.sendPacket(
          targetIp = dev.ipAddress,
          targetPort = dev.port,
          type = "ALERT",
          title = title,
          body = sensitiveBody,
          episodeId = episodeId,
          messageUuid = savedNotif.eventUuid
        )
        if (ok) {
          sentCount++
        } else {
          repository.enqueuePendingMessage(
            PendingDeviceMessageEntity(
              messageUuid = savedNotif.eventUuid,
              episodeId = episodeId,
              targetDeviceName = dev.deviceName,
              targetIp = dev.ipAddress,
              targetPort = dev.port,
              packetType = "ALERT",
              title = title,
              body = sensitiveBody
            )
          )
        }
      }
    }

    if (startInternalCallIfOnline && targetResident != null) {
      callManager.startInternalCall(
        scope = coordinatorScope,
        resident = targetResident,
        visitorName = receptionMachine.currentEpisode.value?.visitorName ?: "Visitante en puerta",
        reason = body,
        localUdpPort = settings.udpAudioPort,
        episodeId = episodeId
      )
    }

    val state = when {
      sentCount > 0 -> DeliveryState.ENVIADO_LAN
      !wifiMesh.hasWifiLanIp() -> DeliveryState.FALLIDO
      else -> savedNotif.deliveryState
    }
    repository.updateNotificationDeliveryByUuid(savedNotif.eventUuid, state)
    return state
  }

  override suspend fun onEpisodeAutomationEvent(trigger: AutomationTrigger, episode: VisitEpisodeEntity) {
    val rules = repository.getEnabledAutomationsOnce().filter { it.trigger == trigger }
    for (rule in rules) {
      val dedupKey = "${episode.episodeId}_${rule.id}"
      if (!firedAutomationKeys.add(dedupKey)) continue
      if (firedAutomationKeys.size > 500) {
        val it = firedAutomationKeys.iterator()
        if (it.hasNext()) { it.next(); it.remove() }
      }
      executeAutomationRule(rule, episode.episodeId)
    }
  }

  private fun startReminderAndScheduleLoop() {
    reminderJob?.cancel()
    reminderJob = coordinatorScope.launch(Dispatchers.IO) {
      while (isActive) {
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val settings = prefs.getOnce()

        val activeReminders = repository.getActiveRemindersOnce()
        for (rem in activeReminders) {
          if (rem.hour == hour && rem.minute == minute && rem.lastTriggeredDay != dayOfYear) {
            repository.updateReminder(rem.copy(lastTriggeredDay = dayOfYear))
            val clip = rem.audioClipId?.let { repository.getAudioClip(it) }
              ?: repository.resolveSpokenHumanAudio(AudioSituation.SALUDO_INICIAL, settings.audioSelectionMode)
            if (clip != null) audioEngine.playClip(clip)

            NotificationHelper.dispatchUnified(
              context = context,
              repository = repository,
              origin = NotificationOrigin.AUTOMATIZACION,
              priority = NotificationPriority.ALTA,
              title = "Recordatorio: ${rem.title}",
              body = rem.detail,
              targetDeviceName = rem.targetDeviceName,
              targetRoute = "actividad",
              channelOverride = NotificationHelper.CHANNEL_REMINDERS,
              hideDetailsOnLockscreen = settings.lockScreenPrivacyHideDetails
            )
            repository.logEvent(EventCategory.AUTOMATIZACION, EventSeverity.INFO, "Recordatorio activado: ${rem.title}", rem.detail)
            broadcastLocalAlert("Recordatorio: ${rem.title}", rem.detail)
          }
        }
        delay(30_000L)
      }
    }
  }

  /**
   * Diagnostic / manual NLU + MFCC test method that evaluates a transcript and updates diagnostic flows
   * as well as feeding ReceptionStateMachine when called from Diagnóstico y Pruebas.
   */
  suspend fun evaluateVoiceTranscript(
    transcript: String,
    speakerSample: MfccAcousticSample? = null,
    alsoRunStateMachine: Boolean = false
  ): PhraseMatchResult {
    val settings = prefs.getOnce()
    val phrases = repository.getEnabledPhrases()
    val residents = repository.getAllResidentsOnce()
    val match = voiceEngine.matchTranscript(transcript, phrases, residents)
    _lastRecognizedMatch.value = match

    if (speakerSample != null && settings.experimentalSpeakerIdEnabled) {
      val profiles = repository.getVoiceProfilesOnce()
      _lastSpeakerMatch.value = speakerEngine.identifyExperimentalSpeaker(speakerSample, profiles, featureEnabled = true)
    }

    repository.logEvent(
      EventCategory.VOZ,
      EventSeverity.INFO,
      "Diagnóstico de frase analizado",
      "Intención: ${match.detectedIntent} • Texto: \"$transcript\""
    )

    if (alsoRunStateMachine) {
      receptionMachine.submitManualVisitorTranscript(coordinatorScope, transcript, "Prueba diagnóstica manual")
    }
    return match
  }

  suspend fun processIncomingSms(sender: String, body: String, isManualTest: Boolean) {
    val settings = prefs.getOnce()
    if (!settings.smsAutoParseEnabled && !isManualTest) return

    if (!isManualTest && security.isSmsDuplicate(sender, body)) {
      repository.logEvent(EventCategory.SMS, EventSeverity.SEGURIDAD, "SMS duplicado bloqueado", "Remitente: $sender")
      return
    }

    val residents = repository.getAllResidentsOnce()
    val matchedResident = residents.firstOrNull {
      val tail = it.phoneNumber.replace(Regex("[^0-9]"), "").takeLast(7)
      tail.length >= 6 && sender.replace(Regex("[^0-9]"), "").endsWith(tail)
    }

    val rules = repository.getEnabledSmsRules()
    val matchedRule = rules.firstOrNull { rule -> body.trim().contains(rule.code.trim(), ignoreCase = true) }

    if (matchedRule != null) {
      if (!isManualTest && matchedRule.requireAuthorizedSender) {
        val authorizedBySender = matchedResident != null && matchedResident.canSendSmsCommands
        val authorizedByToken = security.verifySmsTokenIfRequired(body, settings.homeAuthToken, settings.smsRequireToken)
        if (!authorizedBySender && !authorizedByToken) {
          repository.logEvent(
            EventCategory.SMS,
            EventSeverity.SEGURIDAD,
            "Comando SMS no autorizado rechazado",
            "Código ${matchedRule.code} desde $sender sin token ni permiso."
          )
          return
        }
      }

      repository.logEvent(
        EventCategory.SMS,
        EventSeverity.INFO,
        "Código SMS ${matchedRule.code} ejecutado",
        "Remitente: $sender • ${matchedRule.title}"
      )
      _lastBannerAlert.value = "SMS ${matchedRule.code}: ${matchedRule.title}"

      when (matchedRule.actionType) {
        SmsActionType.PLAY_SITUATION_AUDIO -> {
          val clip = matchedRule.audioClipId?.let { repository.getAudioClip(it) }
            ?: repository.resolveSpokenHumanAudio(AudioSituation.ESPERA_RESPUESTA, settings.audioSelectionMode)
          if (clip != null) audioEngine.playClip(clip)
        }
        SmsActionType.NOTIFY_DEVICES -> {
          NotificationHelper.dispatchUnified(
            context = context,
            repository = repository,
            origin = NotificationOrigin.SMS,
            priority = NotificationPriority.ALTA,
            title = "Código SMS ${matchedRule.code}",
            body = matchedRule.messagePayload,
            targetRoute = "actividad",
            hideDetailsOnLockscreen = settings.lockScreenPrivacyHideDetails
          )
          broadcastLocalAlert("SMS ${matchedRule.code} ($sender)", matchedRule.messagePayload)
        }
        SmsActionType.OPEN_INTERCOM -> {
          NotificationHelper.dispatchUnified(
            context = context,
            repository = repository,
            origin = NotificationOrigin.SMS,
            priority = NotificationPriority.URGENTE,
            title = "Solicitud de llamada interna",
            body = "Código ${matchedRule.code} recibido de $sender",
            targetRoute = "comunicacion",
            hideDetailsOnLockscreen = settings.lockScreenPrivacyHideDetails
          )
          broadcastLocalAlert("Solicitud llamada interna", "Remitente SMS: $sender")
        }
        SmsActionType.UPDATE_AVAILABILITY -> {
          if (matchedResident != null) {
            repository.updateResidentAvailability(matchedResident, AvailabilityStatus.DISPONIBLE)
          }
        }
      }
      runAutomations(AutomationTrigger.CODIGO_SMS_RECIBIDO, matchedRule.code)
    } else {
      repository.logEvent(EventCategory.SMS, EventSeverity.INFO, "SMS recibido de $sender", body)
      _lastBannerAlert.value = "SMS recibido de $sender"
      NotificationHelper.dispatchUnified(
        context = context,
        repository = repository,
        origin = NotificationOrigin.SMS,
        priority = NotificationPriority.NORMAL,
        title = "SMS recibido en centro",
        body = "Nuevo mensaje recibido de $sender",
        sensitiveBody = "$sender: $body",
        targetRoute = "actividad",
        hideDetailsOnLockscreen = settings.lockScreenPrivacyHideDetails
      )
    }
  }

  private suspend fun handleIncomingMeshPacket(packet: LocalMeshPacket) {
    val settings = prefs.getOnce()
    repository.upsertDiscoveredDevice(
      name = packet.senderName,
      model = packet.senderModel,
      androidVer = packet.androidVersion,
      ramMb = packet.ramMb,
      transport = "WIFI_LOCAL",
      ipAddress = packet.senderIp,
      port = packet.senderPort,
      udpAudioPort = packet.udpAudioPort,
      isHub = packet.isHub,
      isAuthorized = packet.authenticated,
      signalStrength = 92,
      batteryPercent = packet.batteryPercent,
      isCharging = packet.isCharging,
      supportsVoskOffline = packet.supportsVoskOffline
    )
    reconcilePresenceFromDevice(packet.senderName, packet.senderIp, PresenceState.EN_CASA_WIFI, 94)
    flushPendingMessagesFor(packet.senderIp, packet.senderPort)

    when (packet.type) {
      "CALL_INVITE", "CALL_RINGING", "CALL_ACCEPT", "CALL_REJECT", "CALL_END", "CALL_REBIND", "CALL_PLAY_AUDIO" -> {
        callManager.handleIncomingSignaling(coordinatorScope, packet, settings.udpAudioPort)
      }
      "ACK_ALERT" -> {
        if (packet.messageUuid.isNotBlank()) {
          repository.updateNotificationDeliveryByUuid(packet.messageUuid, DeliveryState.RECIBIDO_DISPOSITIVO)
        }
      }
      "AUDIO_CLIP_SHARE" -> {
        val bytes = packet.audioBase64?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }
        val savedPath = bytes?.let { audioEngine.saveIncomingAudioBytes(it, "shared_clip") }
        val situation = runCatching { AudioSituation.valueOf(packet.situationName) }.getOrDefault(AudioSituation.SALUDO_INICIAL)
        if (savedPath != null) {
          repository.saveAudioClip(
            AudioClipEntity(
              title = packet.title.ifBlank { "Audio compartido (${situation.label})" },
              category = situation.defaultCategory,
              situation = situation,
              filePath = savedPath,
              isHumanRecording = true,
              durationSeconds = 3
            )
          )
          repository.logEvent(EventCategory.RED_LOCAL, EventSeverity.INFO, "Audio humano sincronizado de ${packet.senderName}", "${situation.label} • ${packet.title}")
          _lastBannerAlert.value = "Audio sincronizado: ${packet.title}"
        }
      }
      "INTERCOM_AUDIO" -> {
        val bytes = packet.audioBase64?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }
        val savedPath = bytes?.let { audioEngine.saveIncomingAudioBytes(it, "msg_audio") }
        if (savedPath != null) {
          audioEngine.playFile(savedPath, "Audio de ${packet.senderName}")
          repository.saveAudioClip(
            AudioClipEntity(
              title = "Nota recibida de ${packet.senderName}",
              category = AudioSituation.SALUDO_INICIAL.defaultCategory,
              situation = AudioSituation.SALUDO_INICIAL,
              filePath = savedPath,
              isHumanRecording = true,
              durationSeconds = 3
            )
          )
        }
        repository.logEvent(EventCategory.RED_LOCAL, EventSeverity.INFO, "Nota de voz de ${packet.senderName}", packet.body)
        _lastBannerAlert.value = "Audio recibido de ${packet.senderName}"
      }
      "COMMAND", "CHAT", "ALERT" -> {
        repository.logEvent(EventCategory.RED_LOCAL, EventSeverity.INFO, "${packet.senderName}: ${packet.title}", packet.body, packet.episodeId)
        _lastBannerAlert.value = "${packet.senderName}: ${packet.title}"
        NotificationHelper.dispatchUnified(
          context = context,
          repository = repository,
          origin = NotificationOrigin.WIFI,
          priority = NotificationPriority.ALTA,
          title = "${packet.senderName} — ${packet.title}",
          body = packet.body,
          sensitiveBody = packet.body,
          targetDeviceName = packet.senderName,
          episodeId = packet.episodeId,
          targetRoute = if (packet.episodeId.isNotBlank()) "recepcion" else "actividad",
          hideDetailsOnLockscreen = settings.lockScreenPrivacyHideDetails
        )
        if (packet.messageUuid.isNotBlank() && packet.senderIp.isNotBlank() && packet.senderPort > 0) {
          wifiMesh.sendPacket(
            targetIp = packet.senderIp,
            targetPort = packet.senderPort,
            type = "ACK_ALERT",
            title = "Recibido",
            body = "Confirmado en ${settings.nodeName}",
            messageUuid = packet.messageUuid
          )
        }
      }
    }
  }

  suspend fun shareHumanClipsToAuthorizedDevices(): Pair<Int, Int> {
    val clips = repository.getAllAudioClipsOnce().filter { it.isHumanRecording && !it.filePath.isNullOrBlank() }
    val peers = repository.getAllDevicesOnce().filter { it.isAuthorized && it.ipAddress.isNotBlank() && it.ipAddress != wifiMesh.localIp.value }
    if (clips.isEmpty() || peers.isEmpty()) return 0 to 0

    var sentTotal = 0
    for (peer in peers) {
      for (clip in clips) {
        val ok = wifiMesh.sendPacket(
          targetIp = peer.ipAddress,
          targetPort = peer.port,
          type = "AUDIO_CLIP_SHARE",
          title = clip.title,
          body = clip.situation.suggestedScript,
          situationName = clip.situation.name,
          audioFilePath = clip.filePath
        )
        if (ok) sentTotal++
      }
    }
    repository.logEvent(EventCategory.RED_LOCAL, EventSeverity.INFO, "Audios humanos compartidos", "$sentTotal envíos completados hacia ${peers.size} dispositivo(s).")
    return sentTotal to peers.size
  }

  private suspend fun flushPendingMessagesFor(ip: String, port: Int) {
    val pending = repository.getPendingMessagesOnce().filter { it.targetIp == ip }
    for (msg in pending) {
      val ok = wifiMesh.sendPacket(
        targetIp = ip,
        targetPort = port,
        type = msg.packetType,
        title = msg.title,
        body = msg.body,
        episodeId = msg.episodeId,
        messageUuid = msg.messageUuid
      )
      if (ok) {
        repository.markPendingDelivered(msg.id)
        if (msg.messageUuid.isNotBlank()) {
          repository.updateNotificationDeliveryByUuid(msg.messageUuid, DeliveryState.ENVIADO_LAN)
        }
        repository.logEvent(EventCategory.RED_LOCAL, EventSeverity.INFO, "Aviso pendiente entregado", "Enviado a ${msg.targetDeviceName}: ${msg.title}", msg.episodeId)
      } else {
        repository.incrementPendingRetry(msg)
      }
    }
  }

  private suspend fun reconcilePresenceFromDevice(deviceName: String, addressOrIp: String, newState: PresenceState, confidence: Int) {
    val residents = repository.getAllResidentsOnce()
    for (res in residents) {
      val matchesName = res.linkedDeviceName.isNotBlank() &&
        (deviceName.contains(res.linkedDeviceName, ignoreCase = true) || res.linkedDeviceName.contains(deviceName, ignoreCase = true))
      val matchesAddr = res.linkedDeviceAddress.isNotBlank() && res.linkedDeviceAddress.equals(addressOrIp, ignoreCase = true)
      if (matchesName || matchesAddr) {
        val wasAbsent = res.presenceState == PresenceState.AUSENTE
        repository.updateResidentPresence(res.id, newState, confidence)
        if (wasAbsent) {
          repository.logEvent(EventCategory.PRESENCIA, EventSeverity.INFO, "${res.name} en alcance local", "Detección: ${newState.label}")
          runAutomations(AutomationTrigger.DISPOSITIVO_CONECTADO, res.name)
        }
      }
    }
  }

  suspend fun broadcastLocalAlert(title: String, body: String, type: String = "ALERT", audioPath: String? = null): Int {
    val devices = repository.getAllDevicesOnce()
    var delivered = 0
    for (dev in devices) {
      if (dev.ipAddress.isNotBlank() && dev.ipAddress != wifiMesh.localIp.value && dev.port > 0) {
        val ok = wifiMesh.sendPacket(dev.ipAddress, dev.port, type, title, body, audioFilePath = audioPath)
        if (ok) {
          delivered++
        } else {
          repository.enqueuePendingMessage(
            PendingDeviceMessageEntity(
              messageUuid = UUID.randomUUID().toString().take(12),
              targetDeviceName = dev.deviceName,
              targetIp = dev.ipAddress,
              targetPort = dev.port,
              packetType = type,
              title = title,
              body = body
            )
          )
        }
      } else if (dev.bluetoothAddress.isNotBlank()) {
        val ok = bluetoothManager.sendRfcommMessage(dev.bluetoothAddress, prefs.getOnce().nodeName, title, body)
        if (ok) delivered++
      }
    }
    return delivered
  }

  suspend fun startInternalCallToResident(resident: ResidentEntity, visitorName: String, reason: String) {
    val settings = prefs.getOnce()
    val epId = receptionMachine.currentEpisode.value?.episodeId ?: ""
    callManager.startInternalCall(coordinatorScope, resident, visitorName, reason, settings.udpAudioPort, epId)
  }

  suspend fun setHomeMode(mode: HomeMode) {
    prefs.setHomeMode(mode)
    repository.logEvent(EventCategory.SISTEMA, EventSeverity.INFO, "Modo del hogar: ${mode.label}", "Reglas actualizadas")
    val trig = when (mode) {
      HomeMode.NOCTURNO -> AutomationTrigger.MODO_NOCTURNO
      HomeMode.AUSENTE -> AutomationTrigger.MODO_AUSENTE
      HomeMode.EN_CASA -> AutomationTrigger.MODO_EN_CASA
      HomeMode.PERSONALIZADO -> AutomationTrigger.MODO_PERSONALIZADO
    }
    runAutomations(trig, mode.label)
  }

  suspend fun runAutomations(trigger: AutomationTrigger, param: String) {
    val rules = repository.getEnabledAutomationsOnce().filter { it.trigger == trigger }
    for (rule in rules) {
      executeAutomationRule(rule, "")
    }
  }

  private suspend fun executeAutomationRule(rule: com.example.data.db.AutomationRuleEntity, episodeId: String) {
    val settings = prefs.getOnce()
    repository.incrementAutomationCount(rule.id)
    when (rule.action) {
      AutomationAction.REPRODUCIR_AUDIO -> {
        val clip = rule.audioClipId?.let { repository.getAudioClip(it) }
          ?: repository.resolveSpokenHumanAudio(AudioSituation.SALUDO_INICIAL, settings.audioSelectionMode)
        if (clip != null) audioEngine.playClip(clip)
      }
      AutomationAction.INICIAR_LLAMADA_INTERNA -> {
        val res = repository.getAllResidentsOnce().firstOrNull { it.availability == AvailabilityStatus.DISPONIBLE }
        if (res != null) startInternalCallToResident(res, "Recepción", rule.actionParam.ifBlank { rule.name })
      }
      AutomationAction.NOTIFICAR_DISPOSITIVOS -> broadcastLocalAlert(rule.name, rule.actionParam)
      AutomationAction.ENVIAR_SENAL_SMS -> {
        val res = repository.getAllResidentsOnce().firstOrNull { it.phoneNumber.isNotBlank() }
        if (res != null) telephony.sendSmsOrFallback(res.phoneNumber, "LIBIAMA (${rule.name}): ${rule.actionParam}")
      }
      AutomationAction.CAMBIAR_MODO_HOGAR -> {
        val mode = runCatching { HomeMode.valueOf(rule.actionParam) }.getOrNull() ?: HomeMode.NOCTURNO
        prefs.setHomeMode(mode)
      }
      AutomationAction.ENRUNAR_ALTAVOZ_BT -> {
        prefs.setAudioOutputRoute(AudioOutputRoute.BLUETOOTH_SPEAKER)
        audioEngine.applyAudioRoute(AudioOutputRoute.BLUETOOTH_SPEAKER)
      }
    }
    repository.logEvent(
      EventCategory.AUTOMATIZACION,
      EventSeverity.INFO,
      "Regla ejecutada: ${rule.name}",
      "${rule.trigger.label} -> ${rule.action.label}",
      episodeId
    )
  }
}
