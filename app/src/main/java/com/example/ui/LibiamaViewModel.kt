package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.LibiamaApplication
import com.example.data.db.AudioClipEntity
import com.example.data.db.AutomationRuleEntity
import com.example.data.db.CallRecordEntity
import com.example.data.db.ConnectedDeviceEntity
import com.example.data.db.EventLogEntity
import com.example.data.db.PendingDeviceMessageEntity
import com.example.data.db.PhraseTriggerEntity
import com.example.data.db.ReminderEntity
import com.example.data.db.ResidentEntity
import com.example.data.db.SmsCodeRuleEntity
import com.example.data.db.VisitorMessageEntity
import com.example.data.db.VoiceProfileEntity
import com.example.data.model.AudioClipCategory
import com.example.data.model.AudioOutputRoute
import com.example.data.model.AudioSelectionMode
import com.example.data.model.AudioSituation
import com.example.data.model.AutomationAction
import com.example.data.model.AutomationTrigger
import com.example.data.model.AvailabilityStatus
import com.example.data.model.CommPreference
import com.example.data.model.DeviceRole
import com.example.data.model.EventCategory
import com.example.data.model.EventSeverity
import com.example.data.model.FamilyRole
import com.example.data.model.HomeMode
import com.example.data.model.PresenceState
import com.example.data.model.SmsActionType
import com.example.data.model.ThemeMode
import com.example.data.preferences.HubSettings
import com.example.service.ActiveInternalCall
import com.example.service.BtPeerInfo
import com.example.service.DeviceCapabilities
import com.example.service.LibiamaHubService
import com.example.service.PhraseMatchResult
import com.example.service.SpeakerMatchResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibiamaViewModel(application: Application) : AndroidViewModel(application) {
  private val app = application as LibiamaApplication
  val coordinator = app.coordinator
  private val repo = coordinator.repository
  private val prefs = coordinator.prefs
  val capabilities: DeviceCapabilities = coordinator.capabilities

  private val _isInitialLoading = MutableStateFlow(true)
  val isInitialLoading: StateFlow<Boolean> = _isInitialLoading.asStateFlow()

  val settings: StateFlow<HubSettings> = prefs.settingsFlow
    .onEach { _isInitialLoading.value = false }
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HubSettings())

  val residents: StateFlow<List<ResidentEntity>> = repo.residents
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val voiceProfiles: StateFlow<List<VoiceProfileEntity>> = repo.voiceProfiles
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val phraseTriggers: StateFlow<List<PhraseTriggerEntity>> = repo.phraseTriggers
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val audioClips: StateFlow<List<AudioClipEntity>> = repo.audioClips
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val smsRules: StateFlow<List<SmsCodeRuleEntity>> = repo.smsRules
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val connectedDevices: StateFlow<List<ConnectedDeviceEntity>> = repo.connectedDevices
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val pendingMessages: StateFlow<List<PendingDeviceMessageEntity>> = repo.pendingMessages
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val callRecords: StateFlow<List<CallRecordEntity>> = repo.callRecords
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val visitorMessages: StateFlow<List<VisitorMessageEntity>> = repo.visitorMessages
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val reminders: StateFlow<List<ReminderEntity>> = repo.reminders
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val automations: StateFlow<List<AutomationRuleEntity>> = repo.automations
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val eventLogs: StateFlow<List<EventLogEntity>> = repo.eventLogs
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val isKnockMonitoring: StateFlow<Boolean> = coordinator.knockMonitor.isMonitoring
  val audioLevel: StateFlow<Float> = coordinator.knockMonitor.currentLevel
  val waveformBars: StateFlow<List<Float>> = coordinator.knockMonitor.waveformBars
  val knockError: StateFlow<String?> = coordinator.knockMonitor.lastError

  val isVoiceListening: StateFlow<Boolean> = coordinator.voiceEngine.isListening
  val voiceStatusNote: StateFlow<String> = coordinator.voiceEngine.statusNote
  val lastPhraseMatch: StateFlow<PhraseMatchResult?> = coordinator.lastRecognizedMatch
  val lastSpeakerMatch: StateFlow<SpeakerMatchResult?> = coordinator.lastSpeakerMatch

  val isRecordingAudio: StateFlow<Boolean> = coordinator.audioEngine.isRecording
  val isPlayingAudio: StateFlow<Boolean> = coordinator.audioEngine.isPlaying
  val playingClipTitle: StateFlow<String?> = coordinator.audioEngine.playingClipTitle
  val activeAudioRoute: StateFlow<AudioOutputRoute> = coordinator.audioEngine.activeRoute
  val btAudioConnected: StateFlow<Boolean> = coordinator.audioEngine.bluetoothAudioConnected

  val localIp: StateFlow<String> = coordinator.wifiMesh.localIp
  val localPort: StateFlow<Int> = coordinator.wifiMesh.boundPort
  val isWifiServerRunning: StateFlow<Boolean> = coordinator.wifiMesh.isServerRunning
  val isWifiScanning: StateFlow<Boolean> = coordinator.wifiMesh.isScanning

  val isBtEnabled: StateFlow<Boolean> = coordinator.bluetoothManager.isBluetoothEnabled
  val isBtDiscovering: StateFlow<Boolean> = coordinator.bluetoothManager.isDiscovering
  val pairedBtDevices: StateFlow<List<BtPeerInfo>> = coordinator.bluetoothManager.pairedDevices
  val nearbyBtDevices: StateFlow<List<BtPeerInfo>> = coordinator.bluetoothManager.nearbyDiscovered

  val hubServiceRunning: StateFlow<Boolean> = coordinator.hubServiceRunning
  val bannerAlert: StateFlow<String?> = coordinator.lastBannerAlert

  // Internal Call State
  val activeCall: StateFlow<ActiveInternalCall?> = coordinator.callManager.activeCall
  val isCallMuted: StateFlow<Boolean> = coordinator.callManager.isMuted
  val isCallSpeaker: StateFlow<Boolean> = coordinator.callManager.isSpeakerOn
  val callWaveLevel: StateFlow<Float> = coordinator.callManager.liveWaveLevel

  private val _uiConfirmation = MutableStateFlow<String?>(null)
  val uiConfirmation: StateFlow<String?> = _uiConfirmation.asStateFlow()

  private val _isIntercomTransmitting = MutableStateFlow(false)
  val isIntercomTransmitting: StateFlow<Boolean> = _isIntercomTransmitting.asStateFlow()

  private val _isEnrollingVoice = MutableStateFlow(false)
  val isEnrollingVoice: StateFlow<Boolean> = _isEnrollingVoice.asStateFlow()

  private fun showConfirmation(msg: String) {
    viewModelScope.launch {
      _uiConfirmation.value = msg
      delay(2800L)
      if (_uiConfirmation.value == msg) _uiConfirmation.value = null
    }
  }

  fun clearBannerAlert() = coordinator.clearBannerAlert()

  // Settings & System
  fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefs.setThemeMode(mode) }
  fun setHomeMode(mode: HomeMode) = viewModelScope.launch {
    coordinator.setHomeMode(mode)
    showConfirmation("Modo del hogar: ${mode.label}")
  }

  fun setDeviceRole(role: DeviceRole) = viewModelScope.launch {
    prefs.setDeviceRole(role)
    val s = prefs.getOnce()
    coordinator.wifiMesh.updateIdentity(s.nodeName, role == DeviceRole.HUB_J4, s.homeAuthToken, s.udpAudioPort, capabilities.totalRamMb)
    repo.logEvent(EventCategory.SISTEMA, EventSeverity.INFO, "Rol actualizado", role.label)
    showConfirmation("Rol: ${role.label}")
  }

  fun setNodeName(name: String) = viewModelScope.launch {
    prefs.setNodeName(name)
    showConfirmation("Nombre del equipo guardado")
  }

  fun setHomeAuthToken(token: String) = viewModelScope.launch {
    if (token.trim().length < 4) {
      showConfirmation("El código del hogar debe tener al menos 4 caracteres")
      return@launch
    }
    prefs.setHomeAuthToken(token)
    val s = prefs.getOnce()
    coordinator.wifiMesh.updateIdentity(s.nodeName, s.deviceRole == DeviceRole.HUB_J4, token.trim(), s.udpAudioPort, capabilities.totalRamMb)
    showConfirmation("Clave del hogar actualizada")
  }

  fun setAutoStartOnBoot(enabled: Boolean) = viewModelScope.launch {
    prefs.setAutoStartOnBoot(enabled)
    showConfirmation(if (enabled) "Auto-inicio al reiniciar activado" else "Auto-inicio desactivado")
  }

  fun setLowPowerOptimization(enabled: Boolean) = viewModelScope.launch {
    prefs.setLowPowerOptimization(enabled)
    showConfirmation(if (enabled) "Optimización de batería y memoria activa" else "Modo estándar")
  }

  // Background Service & Reception
  fun toggleHubForegroundService(enable: Boolean) {
    if (enable) {
      LibiamaHubService.start(app)
      showConfirmation("Servicio persistente LIBIAMA iniciado")
    } else {
      LibiamaHubService.stop(app)
      showConfirmation("Servicio en segundo plano detenido")
    }
  }

  fun toggleKnockMonitoring(enable: Boolean) = viewModelScope.launch {
    prefs.setKnockMonitoring(enable)
    if (enable) {
      coordinator.knockMonitor.updateSensitivity(settings.value.knockSensitivity)
      coordinator.knockMonitor.start(viewModelScope)
      if (hubServiceRunning.value && coordinator.knockMonitor.hasRecordPermission()) {
        LibiamaHubService.start(app)
      }
      repo.logEvent(EventCategory.RECEPCION, EventSeverity.INFO, "Detección acústica activa", "Sensibilidad ${(settings.value.knockSensitivity * 100).toInt()}%")
      showConfirmation("Detector de golpes encendido")
    } else {
      coordinator.knockMonitor.stop()
      repo.logEvent(EventCategory.RECEPCION, EventSeverity.INFO, "Detección acústica pausada", "Micrófono en reposo")
      showConfirmation("Detector pausado")
    }
  }

  fun setKnockSensitivity(value: Float) = viewModelScope.launch {
    prefs.setKnockSensitivity(value)
    coordinator.knockMonitor.updateSensitivity(value)
  }

  // Voice Recognition & Speaker Profiling (Separated)
  fun startVoiceRecognitionCapture() {
    coordinator.voiceEngine.startSingleCapture { transcript ->
      viewModelScope.launch {
        coordinator.evaluateVoiceTranscript(transcript)
      }
    }
  }

  fun processTextCommand(text: String) = viewModelScope.launch {
    if (text.isBlank()) return@launch
    val match = coordinator.evaluateVoiceTranscript(text)
    showConfirmation("Intención: ${match.detectedIntent}")
  }

  fun enrollSpeakerProfile(resident: ResidentEntity) = viewModelScope.launch {
    if (!coordinator.speakerEngine.hasMicPermission()) {
      showConfirmation("Permiso de micrófono necesario para registrar voz")
      return@launch
    }
    _isEnrollingVoice.value = true
    val vec = coordinator.speakerEngine.captureAcousticSample(2400L)
    _isEnrollingVoice.value = false
    if (vec != null) {
      repo.saveVoiceProfile(
        VoiceProfileEntity(
          residentId = resident.id,
          residentName = resident.name,
          avgPitchHz = vec.avgPitchHz,
          spectralCentroid = vec.spectralCentroid,
          rmsEnergy = vec.rmsEnergy
        )
      )
      repo.logEvent(EventCategory.VOZ, EventSeverity.INFO, "Perfil de voz registrado", "${resident.name} (${vec.avgPitchHz.toInt()} Hz)")
      showConfirmation("Perfil de voz guardado para ${resident.name}")
    } else {
      showConfirmation("No se detectó voz suficiente, intenta hablar más cerca")
    }
  }

  fun verifySpeakerSample() = viewModelScope.launch {
    if (!coordinator.speakerEngine.hasMicPermission()) {
      showConfirmation("Permiso de micrófono requerido")
      return@launch
    }
    _isEnrollingVoice.value = true
    val vec = coordinator.speakerEngine.captureAcousticSample(2000L)
    _isEnrollingVoice.value = false
    val result = coordinator.speakerEngine.identifySpeaker(vec, repo.getVoiceProfilesOnce())
    showConfirmation(result.advisoryNote)
  }

  fun deleteVoiceProfile(id: Long) = viewModelScope.launch { repo.deleteVoiceProfile(id) }

  fun addPhraseTrigger(phrase: String, intentGroup: String, residentId: Long?, situation: AudioSituation) = viewModelScope.launch {
    if (phrase.isBlank()) return@launch
    repo.savePhraseTrigger(
      PhraseTriggerEntity(
        phrase = phrase.trim(),
        intentGroup = intentGroup.trim().ifBlank { "SOLICITUD_VISITA" },
        targetResidentId = residentId,
        situation = situation,
        isEnabled = true
      )
    )
    showConfirmation("Frase clave agregada")
  }

  fun togglePhraseTrigger(trigger: PhraseTriggerEntity, enabled: Boolean) = viewModelScope.launch {
    repo.togglePhraseTrigger(trigger, enabled)
  }

  fun deletePhraseTrigger(id: Long) = viewModelScope.launch { repo.deletePhraseTrigger(id) }

  // Residents / Personas
  fun saveResident(resident: ResidentEntity) = viewModelScope.launch {
    if (resident.name.isBlank()) return@launch
    repo.saveResident(resident)
    repo.logEvent(EventCategory.PRESENCIA, EventSeverity.INFO, "Persona guardada", "${resident.name} (${resident.familyRole.label})")
    showConfirmation("${resident.name} guardado")
  }

  fun assignResidentPhoto(resident: ResidentEntity, uri: Uri) = viewModelScope.launch {
    val path = coordinator.audioEngine.importAvatarFromUri(uri)
    if (path != null) {
      repo.saveResident(resident.copy(photoPath = path))
      showConfirmation("Fotografía actualizada")
    }
  }

  fun updateAvailability(resident: ResidentEntity, status: AvailabilityStatus) = viewModelScope.launch {
    repo.updateResidentAvailability(resident, status)
    showConfirmation("${resident.name}: ${status.label}")
  }

  fun deleteResident(id: Long) = viewModelScope.launch {
    repo.deleteResident(id)
    showConfirmation("Persona eliminada")
  }

  // Internal LIBIAMA Calls
  fun startInternalCall(resident: ResidentEntity, visitorName: String, reason: String) = viewModelScope.launch {
    coordinator.startInternalCallToResident(resident, visitorName, reason)
  }

  fun acceptIncomingCall() = viewModelScope.launch {
    coordinator.callManager.acceptIncomingCall(viewModelScope, settings.value.udpAudioPort)
  }

  fun rejectIncomingCall() = coordinator.callManager.rejectIncomingCall(viewModelScope)
  fun endInternalCall() = coordinator.callManager.endCall(viewModelScope)
  fun dismissCallOverlay() = coordinator.callManager.dismissCallOverlay()
  fun toggleCallMute() = coordinator.callManager.toggleMute()
  fun toggleCallSpeaker() = coordinator.callManager.toggleSpeaker()
  fun playClipDuringCall(clip: AudioClipEntity) = coordinator.callManager.playClipInCall(viewModelScope, clip.title, clip.id)

  // SMS Dispatch & Code Rules
  fun sendSmsToResident(resident: ResidentEntity, message: String) = viewModelScope.launch {
    val res = coordinator.telephony.sendSmsOrFallback(resident.phoneNumber, message)
    repo.logEvent(EventCategory.SMS, EventSeverity.INFO, "SMS a ${resident.name}", res.message)
    showConfirmation(res.message)
  }

  fun saveSmsRule(code: String, title: String, actionType: SmsActionType, payload: String, audioClipId: Long?, requireAuth: Boolean) = viewModelScope.launch {
    if (code.isBlank() || title.isBlank()) return@launch
    repo.saveSmsRule(
      SmsCodeRuleEntity(
        code = code.trim(),
        title = title.trim(),
        actionType = actionType,
        audioClipId = audioClipId,
        messagePayload = payload.trim().ifBlank { title.trim() },
        requireAuthorizedSender = requireAuth,
        isEnabled = true
      )
    )
    showConfirmation("Regla SMS ${code.trim()} guardada")
  }

  fun toggleSmsRule(rule: SmsCodeRuleEntity, enabled: Boolean) = viewModelScope.launch { repo.toggleSmsRule(rule, enabled) }
  fun deleteSmsRule(id: Long) = viewModelScope.launch { repo.deleteSmsRule(id) }
  fun setSmsAutoParse(enabled: Boolean) = viewModelScope.launch { prefs.setSmsAutoParse(enabled) }
  fun setSmsRequireToken(enabled: Boolean) = viewModelScope.launch { prefs.setSmsRequireToken(enabled) }

  fun testIncomingSmsCode(sender: String, body: String) = viewModelScope.launch {
    if (body.isBlank()) return@launch
    coordinator.processIncomingSms(sender.ifBlank { "Prueba local" }, body, isManualTest = true)
    showConfirmation("Código SMS evaluado")
  }

  // Reception Mailbox (with explicit consent)
  fun submitVisitorMessage(visitorName: String, residentName: String, note: String, audioPath: String?, durationSec: Int, consentGiven: Boolean) = viewModelScope.launch {
    if (audioPath != null && !consentGiven) {
      showConfirmation("Se requiere consentimiento del visitante para guardar audio")
      return@launch
    }
    val cleanVisitor = visitorName.trim().ifBlank { "Visitante" }
    val cleanResident = residentName.trim().ifBlank { "Hogar" }
    repo.saveVisitorMessage(
      VisitorMessageEntity(
        visitorName = cleanVisitor,
        requestedResidentName = cleanResident,
        noteText = note.trim().ifBlank { if (audioPath != null) "Mensaje grabado con consentimiento." else "Solicitud registrada en recepción." },
        audioFilePath = if (consentGiven) audioPath else null,
        durationSeconds = if (consentGiven) durationSec else 0,
        recordingConsentGiven = consentGiven,
        isRead = false
      )
    )
    coordinator.broadcastLocalAlert("Visita registrada: $cleanVisitor", "Para $cleanResident")
    showConfirmation("Mensaje guardado en buzón")
  }

  fun markVisitorRead(id: Long) = viewModelScope.launch { repo.markVisitorMessageRead(id) }
  fun deleteVisitorMessage(id: Long) = viewModelScope.launch { repo.deleteVisitorMessage(id) }

  // Pre-recorded Audio Library (NO TTS)
  fun setAudioOutputRoute(route: AudioOutputRoute) = viewModelScope.launch {
    prefs.setAudioOutputRoute(route)
    coordinator.audioEngine.applyAudioRoute(route)
    showConfirmation(coordinator.audioEngine.statusMessage.value ?: route.label)
  }

  fun setAudioSelectionMode(mode: AudioSelectionMode) = viewModelScope.launch {
    prefs.setAudioSelectionMode(mode)
    showConfirmation("Selección de audio: ${mode.label}")
  }

  fun startAudioRecording(prefix: String = "clip"): Boolean {
    val ok = coordinator.audioEngine.startRecording(prefix)
    if (!ok) showConfirmation(coordinator.audioEngine.statusMessage.value ?: "Error al grabar")
    return ok
  }

  fun stopAndSaveAudioRecording(title: String, category: AudioClipCategory, situation: AudioSituation) = viewModelScope.launch {
    val result = coordinator.audioEngine.stopRecording()
    if (result != null) {
      repo.saveAudioClip(
        AudioClipEntity(
          title = title.trim().ifBlank { "Audio ${category.label}" },
          category = category,
          situation = situation,
          filePath = result.first,
          durationSeconds = result.second
        )
      )
      showConfirmation("Audio guardado (${result.second}s)")
    }
  }

  fun stopRecordingForVisitor(): Pair<String, Int>? = coordinator.audioEngine.stopRecording()

  fun importAudioFile(uri: Uri, title: String, category: AudioClipCategory, situation: AudioSituation) = viewModelScope.launch {
    val imported = coordinator.audioEngine.importAudioFromUri(uri)
    if (imported != null) {
      repo.saveAudioClip(
        AudioClipEntity(
          title = title.trim().ifBlank { "Audio importado" },
          category = category,
          situation = situation,
          filePath = imported.first,
          durationSeconds = imported.second
        )
      )
      showConfirmation("Archivo de audio importado")
    } else {
      showConfirmation("No se pudo importar el archivo de audio")
    }
  }

  fun setFallbackAudio(clipId: Long) = viewModelScope.launch {
    repo.setFallbackAudio(clipId)
    showConfirmation("Audio alternativo de respaldo actualizado")
  }

  fun playAudioClip(clip: AudioClipEntity) = coordinator.audioEngine.playClip(clip)
  fun playAudioFile(path: String) = coordinator.audioEngine.playFile(path)
  fun stopPlayback() = coordinator.audioEngine.stopPlayback()
  fun deleteAudioClip(id: Long) = viewModelScope.launch {
    repo.deleteAudioClip(id)
    showConfirmation("Audio eliminado")
  }

  fun toggleVoluntaryIntercom() = viewModelScope.launch {
    if (!_isIntercomTransmitting.value) {
      val started = coordinator.audioEngine.startRecording("intercom_tx")
      if (started) {
        _isIntercomTransmitting.value = true
        showConfirmation("Grabando nota de intercomunicador...")
      } else {
        showConfirmation(coordinator.audioEngine.statusMessage.value ?: "Permiso de micrófono requerido")
      }
    } else {
      _isIntercomTransmitting.value = false
      val rec = coordinator.audioEngine.stopRecording()
      if (rec != null) {
        val sent = coordinator.broadcastLocalAlert(
          title = "Nota de voz interna",
          body = "Audio directo (${rec.second}s)",
          type = "INTERCOM_AUDIO",
          audioPath = rec.first
        )
        repo.logEvent(EventCategory.RED_LOCAL, EventSeverity.INFO, "Nota de voz enviada", "Entregada a $sent dispositivo(s)")
        showConfirmation(if (sent > 0) "Enviado a $sent equipo(s)" else "Guardado en espera de nodos en línea")
      }
    }
  }

  // Devices & Network
  fun scanWifiPeers() {
    coordinator.wifiMesh.refreshLocalIp()
    coordinator.wifiMesh.startNsdDiscovery()
    showConfirmation("Buscando dispositivos LIBIAMA en Wi-Fi local...")
  }

  fun scanBluetoothDevices() {
    coordinator.bluetoothManager.refreshPairedDevices()
    coordinator.bluetoothManager.startDiscovery()
    showConfirmation(coordinator.bluetoothManager.statusMessage.value ?: "Escaneando Bluetooth...")
  }

  fun addManualDevice(name: String, ip: String, port: Int) = viewModelScope.launch {
    if (name.isBlank() || ip.isBlank()) return@launch
    repo.upsertDiscoveredDevice(name = name.trim(), transport = "WIFI_LOCAL", ipAddress = ip.trim(), port = port, isAuthorized = true)
    val ok = coordinator.wifiMesh.sendPacket(ip.trim(), port, "PING", "Enlace LIBIAMA", "Verificado desde ${settings.value.nodeName}")
    showConfirmation(if (ok) "Dispositivo conectado y autenticado" else "Equipo registrado en espera de conexión")
  }

  fun toggleDeviceAuthorization(device: ConnectedDeviceEntity) = viewModelScope.launch {
    repo.authorizeDevice(device, !device.isAuthorized)
    showConfirmation(if (!device.isAuthorized) "${device.deviceName} autorizado" else "Autorización revocada")
  }

  fun sendMessageToDevice(device: ConnectedDeviceEntity, message: String) = viewModelScope.launch {
    if (message.isBlank()) return@launch
    val ok = if (device.ipAddress.isNotBlank() && device.port > 0) {
      coordinator.wifiMesh.sendPacket(device.ipAddress, device.port, "CHAT", "Mensaje interno", message)
    } else if (device.bluetoothAddress.isNotBlank()) {
      coordinator.bluetoothManager.sendRfcommMessage(device.bluetoothAddress, settings.value.nodeName, "Mensaje BT", message)
    } else false

    if (!ok && device.ipAddress.isNotBlank()) {
      repo.enqueuePendingMessage(
        PendingDeviceMessageEntity(
          targetDeviceName = device.deviceName,
          targetIp = device.ipAddress,
          targetPort = device.port,
          packetType = "CHAT",
          title = "Mensaje interno",
          body = message
        )
      )
    }
    repo.logEvent(EventCategory.RED_LOCAL, EventSeverity.INFO, "Mensaje a ${device.deviceName}", if (ok) message else "En cola pendiente: $message")
    showConfirmation(if (ok) "Mensaje enviado" else "Guardado en cola pendiente hasta que reconecte")
  }

  fun broadcastMessageToAll(title: String, message: String) = viewModelScope.launch {
    if (message.isBlank()) return@launch
    val delivered = coordinator.broadcastLocalAlert(title.ifBlank { "Aviso del Hogar" }, message, type = "COMMAND")
    repo.logEvent(EventCategory.RED_LOCAL, EventSeverity.INFO, "Difusión en red local", "$message ($delivered equipos alcanzados)")
    showConfirmation("Enviado a $delivered dispositivo(s)")
  }

  fun deleteDevice(id: Long) = viewModelScope.launch { repo.deleteDevice(id) }

  // Automations
  fun saveAutomation(existingId: Long = 0, name: String, trigger: AutomationTrigger, triggerParam: String, action: AutomationAction, actionParam: String, audioClipId: Long? = null) = viewModelScope.launch {
    if (name.isBlank()) return@launch
    repo.saveAutomation(
      AutomationRuleEntity(
        id = existingId,
        name = name.trim(),
        trigger = trigger,
        triggerParam = triggerParam.trim(),
        action = action,
        actionParam = actionParam.trim().ifBlank { name.trim() },
        audioClipId = audioClipId,
        isEnabled = true
      )
    )
    showConfirmation("Automatización guardada")
  }

  fun toggleAutomation(rule: AutomationRuleEntity, enabled: Boolean) = viewModelScope.launch { repo.toggleAutomation(rule, enabled) }
  fun deleteAutomation(id: Long) = viewModelScope.launch { repo.deleteAutomation(id) }

  // Reminders
  fun saveReminder(title: String, detail: String, hour: Int, minute: Int, targetDevice: String, clipId: Long?) = viewModelScope.launch {
    if (title.isBlank()) return@launch
    repo.saveReminder(
      ReminderEntity(
        title = title.trim(),
        detail = detail.trim().ifBlank { "Recordatorio programado" },
        hour = hour.coerceIn(0, 23),
        minute = minute.coerceIn(0, 59),
        targetDeviceName = targetDevice.ifBlank { "Todos los dispositivos" },
        audioClipId = clipId,
        isActive = true
      )
    )
    showConfirmation("Recordatorio programado")
  }

  fun toggleReminder(rem: ReminderEntity, active: Boolean) = viewModelScope.launch { repo.toggleReminder(rem, active) }
  fun deleteReminder(id: Long) = viewModelScope.launch { repo.deleteReminder(id) }

  // Logs & Call History
  fun clearAllLogs() = viewModelScope.launch {
    repo.clearAllLogs()
    showConfirmation("Actividad limpiada")
  }

  fun clearCallHistory() = viewModelScope.launch {
    repo.clearCallRecords()
    showConfirmation("Historial de llamadas limpiado")
  }
}
