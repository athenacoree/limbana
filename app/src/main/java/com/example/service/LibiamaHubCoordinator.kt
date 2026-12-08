package com.example.service

import android.content.Context
import android.util.Base64
import com.example.data.db.AudioClipEntity
import com.example.data.db.ResidentEntity
import com.example.data.model.AudioClipCategory
import com.example.data.model.AudioOutputRoute
import com.example.data.model.AudioSituation
import com.example.data.model.AutomationAction
import com.example.data.model.AutomationTrigger
import com.example.data.model.AvailabilityStatus
import com.example.data.model.DeviceRole
import com.example.data.model.EventCategory
import com.example.data.model.EventSeverity
import com.example.data.model.HomeMode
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

class LibiamaHubCoordinator(
  private val context: Context,
  val repository: LibiamaRepository,
  val prefs: HubPreferencesRepository,
  val capabilities: DeviceCapabilities,
  val security: SecurityAuthManager,
  val knockMonitor: AudioKnockMonitor,
  val voiceEngine: VoicePhraseEngine,
  val speakerEngine: SpeakerProfileEngine,
  val audioEngine: AudioLibraryEngine,
  val wifiMesh: LocalWifiMeshManager,
  val bluetoothManager: BluetoothHubManager,
  val telephony: TelephonySmsController,
  val callManager: LibiamaCallManager
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private val _hubServiceRunning = MutableStateFlow(false)
  val hubServiceRunning: StateFlow<Boolean> = _hubServiceRunning.asStateFlow()

  private val _lastBannerAlert = MutableStateFlow<String?>(null)
  val lastBannerAlert: StateFlow<String?> = _lastBannerAlert.asStateFlow()

  private val _lastRecognizedMatch = MutableStateFlow<PhraseMatchResult?>(null)
  val lastRecognizedMatch: StateFlow<PhraseMatchResult?> = _lastRecognizedMatch.asStateFlow()

  private val _lastSpeakerMatch = MutableStateFlow<SpeakerMatchResult?>(null)
  val lastSpeakerMatch: StateFlow<SpeakerMatchResult?> = _lastSpeakerMatch.asStateFlow()

  private var collectorsStarted = false
  private var reminderJob: Job? = null

  fun initialize() {
    if (collectorsStarted) return
    collectorsStarted = true

    scope.launch(Dispatchers.IO) {
      repository.initializeSystemAssetsIfNeeded()
      val token = prefs.ensureAuthToken()
      val settings = prefs.getOnce()
      knockMonitor.updateSensitivity(settings.knockSensitivity)
      audioEngine.applyAudioRoute(settings.audioOutputRoute)
      wifiMesh.startMesh(
        scope = scope,
        nodeName = settings.nodeName,
        isHub = settings.deviceRole == DeviceRole.HUB_J4,
        preferredPort = settings.localPort,
        homeToken = token,
        udpPort = settings.udpAudioPort,
        ramMb = capabilities.totalRamMb
      )
      bluetoothManager.refreshPairedDevices()
      bluetoothManager.startRfcommServer(scope)
    }

    scope.launch {
      knockMonitor.knockEvents.collect { event ->
        onKnockDetected(event)
      }
    }

    scope.launch {
      wifiMesh.rejectedPackets.collect { reason ->
        repository.logEvent(EventCategory.SISTEMA, EventSeverity.SEGURIDAD, "Paquete LAN bloqueado", reason)
      }
    }

    scope.launch {
      wifiMesh.discoveredPeers.collect { peer ->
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
          isAuthorized = peer.authenticated,
          signalStrength = 90
        )
        reconcilePresenceFromDevice(peer.senderName, peer.senderIp, PresenceState.EN_CASA_WIFI, 92)
        flushPendingMessagesFor(peer.senderIp, peer.senderPort)
      }
    }

    scope.launch {
      wifiMesh.incomingPackets.collect { packet ->
        handleIncomingMeshPacket(packet)
      }
    }

    scope.launch {
      bluetoothManager.incomingBtMessages.collect { (sender, body) ->
        repository.logEvent(EventCategory.RED_LOCAL, EventSeverity.INFO, "Mensaje Bluetooth de $sender", body)
        _lastBannerAlert.value = "Bluetooth ($sender): $body"
        NotificationHelper.postAlert(context, "LIBIAMA Bluetooth — $sender", body)
      }
    }

    scope.launch {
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

  fun setHubServiceState(running: Boolean) {
    _hubServiceRunning.value = running
  }

  fun clearBannerAlert() {
    _lastBannerAlert.value = null
  }

  private fun startReminderAndScheduleLoop() {
    reminderJob?.cancel()
    reminderJob = scope.launch(Dispatchers.IO) {
      while (isActive) {
        val cal = Calendar.getInstance()
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)

        val activeReminders = repository.getActiveRemindersOnce()
        for (rem in activeReminders) {
          if (rem.hour == hour && rem.minute == minute && rem.lastTriggeredDay != dayOfYear) {
            repository.updateReminder(rem.copy(lastTriggeredDay = dayOfYear))
            val clip = rem.audioClipId?.let { repository.getAudioClip(it) }
              ?: repository.resolveAudioForSituation(AudioSituation.BIENVENIDA_VISITA, prefs.getOnce().audioSelectionMode)
            if (clip != null) audioEngine.playClip(clip)
            NotificationHelper.postAlert(context, "Recordatorio: ${rem.title}", rem.detail)
            repository.logEvent(EventCategory.AUTOMATIZACION, EventSeverity.INFO, "Recordatorio activado: ${rem.title}", rem.detail)
            broadcastLocalAlert("Recordatorio: ${rem.title}", rem.detail)
          }
        }
        delay(30_000L)
      }
    }
  }

  private suspend fun onKnockDetected(event: KnockEvent) {
    val settings = prefs.getOnce()
    val pct = (event.peakLevel * 100).toInt()
    val title = "Golpe detectado en recepción (${event.knockCount}x)"
    val detail = "Intensidad acústica $pct%. Evaluando respuestas grabadas."
    repository.logEvent(EventCategory.RECEPCION, EventSeverity.ALERTA, title, detail)
    _lastBannerAlert.value = title
    NotificationHelper.postAlert(context, "LIBIAMA — Visita en recepción", detail)

    val situation = if (settings.homeMode == HomeMode.NOCTURNO) AudioSituation.NOCTURNO else AudioSituation.BIENVENIDA_VISITA
    val clip = repository.resolveAudioForSituation(situation, settings.audioSelectionMode)
    if (clip != null) audioEngine.playClip(clip)

    broadcastLocalAlert(title, detail)
    runAutomations(AutomationTrigger.VISITA_DETECTADA, "")
  }

  suspend fun evaluateVoiceTranscript(transcript: String, speakerSample: AcousticFeatureVector? = null): PhraseMatchResult {
    val settings = prefs.getOnce()
    val phrases = repository.getEnabledPhrases()
    val residents = repository.getAllResidentsOnce()
    val match = voiceEngine.matchTranscript(transcript, phrases, residents)
    _lastRecognizedMatch.value = match

    if (speakerSample != null) {
      val profiles = repository.getVoiceProfilesOnce()
      val speakerRes = speakerEngine.identifySpeaker(speakerSample, profiles)
      _lastSpeakerMatch.value = speakerRes
    }

    val summary = buildString {
      append("Intención: ${match.detectedIntent}")
      match.matchedResident?.let { append(" • Persona: ${it.name}") }
      append(" • Texto: \"$transcript\"")
    }
    repository.logEvent(EventCategory.VOZ, EventSeverity.INFO, "Voz analizada en recepción", summary)

    val situation = if (settings.homeMode == HomeMode.NOCTURNO) AudioSituation.NOCTURNO else match.suggestedSituation
    val clip = repository.resolveAudioForSituation(situation, settings.audioSelectionMode)
    if (clip != null) audioEngine.playClip(clip)

    match.matchedResident?.let { res ->
      broadcastLocalAlert("Visita solicita a ${res.name}", "Motivo detectado: ${match.detectedIntent}")
      runAutomations(AutomationTrigger.VISITA_DETECTADA, res.name)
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
            ?: repository.resolveAudioForSituation(AudioSituation.ESPERA_RESPUESTA, settings.audioSelectionMode)
          if (clip != null) audioEngine.playClip(clip)
        }
        SmsActionType.NOTIFY_DEVICES -> {
          NotificationHelper.postAlert(context, "Código SMS ${matchedRule.code}", matchedRule.messagePayload)
          broadcastLocalAlert("SMS ${matchedRule.code} ($sender)", matchedRule.messagePayload)
        }
        SmsActionType.OPEN_INTERCOM -> {
          NotificationHelper.postAlert(context, "Solicitud de llamada interna", "Código ${matchedRule.code} recibido de $sender")
          broadcastLocalAlert("Solicitud llamada interna", "Remitente SMS: $sender")
        }
        SmsActionType.UPDATE_AVAILABILITY -> {
          if (matchedResident != null) {
            repository.updateResidentAvailability(matchedResident, AvailabilityStatus.DISPONIBLE)
          }
        }
      }
    } else {
      repository.logEvent(EventCategory.SMS, EventSeverity.INFO, "SMS recibido de $sender", body)
      _lastBannerAlert.value = "SMS recibido de $sender"
      NotificationHelper.postAlert(context, "SMS recibido en centro", "$sender: $body")
    }
  }

  private suspend fun handleIncomingMeshPacket(packet: LocalMeshPacket) {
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
      signalStrength = 92
    )
    reconcilePresenceFromDevice(packet.senderName, packet.senderIp, PresenceState.EN_CASA_WIFI, 94)
    flushPendingMessagesFor(packet.senderIp, packet.senderPort)

    when (packet.type) {
      "CALL_INVITE", "CALL_RINGING", "CALL_ACCEPT", "CALL_REJECT", "CALL_END", "CALL_PLAY_AUDIO" -> {
        callManager.handleIncomingSignaling(scope, packet, prefs.getOnce().udpAudioPort)
      }
      "INTERCOM_AUDIO" -> {
        val bytes = packet.audioBase64?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }
        val savedPath = bytes?.let { audioEngine.saveIncomingAudioBytes(it, "msg_audio") }
        if (savedPath != null) {
          audioEngine.playFile(savedPath, "Audio de ${packet.senderName}")
          repository.saveAudioClip(
            AudioClipEntity(
              title = "Audio recibido de ${packet.senderName}",
              category = AudioClipCategory.PERSONALIZADOS,
              situation = AudioSituation.BIENVENIDA_VISITA,
              filePath = savedPath,
              durationSeconds = 3
            )
          )
        }
        repository.logEvent(EventCategory.RED_LOCAL, EventSeverity.INFO, "Nota de voz de ${packet.senderName}", packet.body)
        _lastBannerAlert.value = "Audio recibido de ${packet.senderName}"
      }
      "COMMAND", "CHAT", "ALERT" -> {
        repository.logEvent(EventCategory.RED_LOCAL, EventSeverity.INFO, "${packet.senderName}: ${packet.title}", packet.body)
        _lastBannerAlert.value = "${packet.senderName}: ${packet.title}"
        NotificationHelper.postAlert(context, "${packet.senderName} — ${packet.title}", packet.body)
      }
    }
  }

  private suspend fun flushPendingMessagesFor(ip: String, port: Int) {
    val pending = repository.getPendingMessagesOnce().filter { it.targetIp == ip }
    for (msg in pending) {
      val ok = wifiMesh.sendPacket(ip, port, msg.packetType, msg.title, msg.body)
      if (ok) {
        repository.markPendingDelivered(msg.id)
        repository.logEvent(EventCategory.RED_LOCAL, EventSeverity.INFO, "Aviso pendiente entregado", "Enviado a ${msg.targetDeviceName}: ${msg.title}")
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
            com.example.data.db.PendingDeviceMessageEntity(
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
    callManager.startInternalCall(scope, resident, visitorName, reason, settings.udpAudioPort)
  }

  suspend fun setHomeMode(mode: HomeMode) {
    prefs.setHomeMode(mode)
    repository.logEvent(EventCategory.SISTEMA, EventSeverity.INFO, "Modo del hogar: ${mode.label}", "Reglas actualizadas")
    val trig = when (mode) {
      HomeMode.NOCTURNO -> AutomationTrigger.MODO_NOCTURNO
      HomeMode.AUSENTE -> AutomationTrigger.MODO_AUSENTE
      HomeMode.EN_CASA -> AutomationTrigger.MODO_EN_CASA
    }
    runAutomations(trig, mode.label)
  }

  suspend fun runAutomations(trigger: AutomationTrigger, param: String) {
    val settings = prefs.getOnce()
    val rules = repository.getEnabledAutomationsOnce().filter { it.trigger == trigger }
    for (rule in rules) {
      repository.incrementAutomationCount(rule.id)
      when (rule.action) {
        AutomationAction.REPRODUCIR_AUDIO -> {
          val clip = rule.audioClipId?.let { repository.getAudioClip(it) }
            ?: repository.resolveAudioForSituation(AudioSituation.BIENVENIDA_VISITA, settings.audioSelectionMode)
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
      repository.logEvent(EventCategory.AUTOMATIZACION, EventSeverity.INFO, "Regla ejecutada: ${rule.name}", "${rule.trigger.label} -> ${rule.action.label}")
    }
  }
}
