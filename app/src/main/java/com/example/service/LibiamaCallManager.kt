package com.example.service

import android.content.Context
import com.example.data.db.CallRecordEntity
import com.example.data.db.ConnectedDeviceEntity
import com.example.data.db.PendingDeviceMessageEntity
import com.example.data.db.ResidentEntity
import com.example.data.model.CommPreference
import com.example.data.model.EventCategory
import com.example.data.model.EventSeverity
import com.example.data.model.InternalCallState
import com.example.data.repository.LibiamaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class ActiveInternalCall(
  val callId: String,
  val isIncoming: Boolean,
  val visitorName: String,
  val requestedResidentName: String,
  val residentPhotoPath: String?,
  val reason: String,
  val remoteDeviceName: String,
  val remoteIp: String,
  val remotePort: Int,
  val remoteUdpPort: Int,
  val state: InternalCallState,
  val elapsedSeconds: Int = 0
)

class LibiamaCallManager(
  private val context: Context,
  private val repository: LibiamaRepository,
  private val wifiMesh: LocalWifiMeshManager,
  private val audioEngine: AudioLibraryEngine,
  private val audioStreamer: LocalCallAudioStreamer,
  private val telephony: TelephonySmsController
) {
  private val _activeCall = MutableStateFlow<ActiveInternalCall?>(null)
  val activeCall: StateFlow<ActiveInternalCall?> = _activeCall.asStateFlow()

  val isMuted: StateFlow<Boolean> = audioStreamer.isMuted
  val isSpeakerOn: StateFlow<Boolean> = audioStreamer.isSpeakerOn
  val liveWaveLevel: StateFlow<Float> = audioStreamer.liveWaveLevel

  private var ringTimeoutJob: Job? = null
  private var durationTickerJob: Job? = null

  suspend fun startInternalCall(
    scope: CoroutineScope,
    resident: ResidentEntity,
    visitorName: String,
    reason: String,
    localUdpPort: Int
  ) {
    val cleanVisitor = visitorName.trim().ifBlank { "Visitante en recepción" }
    val cleanReason = reason.trim().ifBlank { "Solicita comunicarse con ${resident.name}" }
    val callId = UUID.randomUUID().toString().take(12)

    val devices = repository.getAllDevicesOnce()
    val targetDevice = devices.firstOrNull { dev ->
      !dev.isHub && (
        (resident.linkedDeviceName.isNotBlank() && dev.deviceName.contains(resident.linkedDeviceName, ignoreCase = true)) ||
          (resident.linkedDeviceAddress.isNotBlank() && dev.ipAddress == resident.linkedDeviceAddress)
        )
    } ?: devices.firstOrNull { !it.isHub && it.isOnline }

    if (targetDevice == null || targetDevice.ipAddress.isBlank()) {
      _activeCall.value = ActiveInternalCall(
        callId = callId,
        isIncoming = false,
        visitorName = cleanVisitor,
        requestedResidentName = resident.name,
        residentPhotoPath = resident.photoPath,
        reason = cleanReason,
        remoteDeviceName = resident.linkedDeviceName.ifBlank { "Sin dispositivo en red" },
        remoteIp = "",
        remotePort = 0,
        remoteUdpPort = 0,
        state = InternalCallState.DISPOSITIVO_DESCONECTADO
      )
      queueOrSignalSms(resident, cleanVisitor, cleanReason, targetDevice)
      saveCallHistory(callId, cleanVisitor, resident.name, resident.linkedDeviceName, cleanReason, InternalCallState.DISPOSITIVO_DESCONECTADO, 0)
      return
    }

    _activeCall.value = ActiveInternalCall(
      callId = callId,
      isIncoming = false,
      visitorName = cleanVisitor,
      requestedResidentName = resident.name,
      residentPhotoPath = resident.photoPath,
      reason = cleanReason,
      remoteDeviceName = targetDevice.deviceName,
      remoteIp = targetDevice.ipAddress,
      remotePort = targetDevice.port,
      remoteUdpPort = targetDevice.udpAudioPort,
      state = InternalCallState.LLAMANDO
    )

    val sent = wifiMesh.sendPacket(
      targetIp = targetDevice.ipAddress,
      targetPort = targetDevice.port,
      type = "CALL_INVITE",
      title = "Llamada Interna LIBIAMA",
      body = cleanReason,
      callId = callId,
      visitorName = cleanVisitor,
      requestedResidentName = resident.name,
      reason = cleanReason
    )

    if (!sent) {
      _activeCall.value = _activeCall.value?.copy(state = InternalCallState.DISPOSITIVO_DESCONECTADO)
      repository.markDeviceOffline(targetDevice.id)
      queueOrSignalSms(resident, cleanVisitor, cleanReason, targetDevice)
      saveCallHistory(callId, cleanVisitor, resident.name, targetDevice.deviceName, cleanReason, InternalCallState.DISPOSITIVO_DESCONECTADO, 0)
      return
    }

    repository.logEvent(
      EventCategory.LLAMADA,
      EventSeverity.INFO,
      "Llamada interna iniciada",
      "Visitante $cleanVisitor -> ${resident.name} (${targetDevice.deviceName})"
    )

    ringTimeoutJob?.cancel()
    ringTimeoutJob = scope.launch {
      delay(28_000L)
      val cur = _activeCall.value
      if (cur != null && cur.callId == callId && cur.state == InternalCallState.LLAMANDO) {
        _activeCall.value = cur.copy(state = InternalCallState.SIN_RESPUESTA)
        wifiMesh.sendPacket(cur.remoteIp, cur.remotePort, "CALL_END", "Sin respuesta", "Tiempo agotado", callId = callId)
        saveCallHistory(callId, cur.visitorName, cur.requestedResidentName, cur.remoteDeviceName, cur.reason, InternalCallState.SIN_RESPUESTA, 0)
        repository.logEvent(EventCategory.LLAMADA, EventSeverity.ALERTA, "Llamada sin respuesta", "${resident.name} no respondió en 28s")
      }
    }
  }

  private suspend fun queueOrSignalSms(
    resident: ResidentEntity,
    visitorName: String,
    reason: String,
    targetDevice: ConnectedDeviceEntity?
  ) {
    if (targetDevice != null && targetDevice.ipAddress.isNotBlank()) {
      repository.enqueuePendingMessage(
        PendingDeviceMessageEntity(
          targetDeviceName = targetDevice.deviceName,
          targetIp = targetDevice.ipAddress,
          targetPort = targetDevice.port,
          packetType = "ALERT",
          title = "Visita perdida para ${resident.name}",
          body = "$visitorName: $reason"
        )
      )
    }
    if ((resident.commPreference == CommPreference.SMS_SIGNAL || resident.commPreference == CommPreference.AUTO_ESCALATE) &&
      resident.phoneNumber.isNotBlank() &&
      telephony.hasSendSmsPermission() &&
      telephony.hasSimReady()) {
      val smsRes = telephony.sendSmsOrFallback(
        resident.phoneNumber,
        "LIBIAMA Aviso: $visitorName busca a ${resident.name} ($reason). Tu dispositivo está fuera de red local."
      )
      repository.logEvent(EventCategory.SMS, EventSeverity.INFO, "Señalización SMS enviada", smsRes.message)
    }
  }

  suspend fun handleIncomingSignaling(scope: CoroutineScope, packet: LocalMeshPacket, localUdpPort: Int) {
    when (packet.type) {
      "CALL_INVITE" -> {
        val residents = repository.getAllResidentsOnce()
        val matchedRes = residents.firstOrNull { it.name.equals(packet.requestedResidentName, ignoreCase = true) }
        _activeCall.value = ActiveInternalCall(
          callId = packet.callId,
          isIncoming = true,
          visitorName = packet.visitorName.ifBlank { "Visitante" },
          requestedResidentName = packet.requestedResidentName.ifBlank { packet.senderName },
          residentPhotoPath = matchedRes?.photoPath,
          reason = packet.reason.ifBlank { packet.body },
          remoteDeviceName = packet.senderName,
          remoteIp = packet.senderIp,
          remotePort = packet.senderPort,
          remoteUdpPort = packet.udpAudioPort,
          state = InternalCallState.LLAMANDO
        )
        audioEngine.playRawResource("libiama_timbre_interno", "Timbre llamada LIBIAMA", loop = true)
        NotificationHelper.postAlert(
          context,
          "Llamada Interna LIBIAMA — ${packet.requestedResidentName}",
          "${packet.visitorName}: ${packet.reason}"
        )
        wifiMesh.sendPacket(packet.senderIp, packet.senderPort, "CALL_RINGING", "Sonando", "Timbre activo", callId = packet.callId)
      }
      "CALL_ACCEPT" -> {
        val cur = _activeCall.value ?: return
        if (cur.callId != packet.callId) return
        ringTimeoutJob?.cancel()
        audioEngine.stopPlayback()
        _activeCall.value = cur.copy(state = InternalCallState.CONECTANDO)
        audioStreamer.startDuplex(scope, localUdpPort, cur.remoteIp, packet.udpAudioPort)
        _activeCall.value = _activeCall.value?.copy(state = InternalCallState.CONECTADA)
        startDurationTicker(scope)
      }
      "CALL_REJECT" -> {
        val cur = _activeCall.value ?: return
        if (cur.callId != packet.callId) return
        ringTimeoutJob?.cancel()
        audioEngine.stopPlayback()
        audioStreamer.stopDuplex()
        _activeCall.value = cur.copy(state = InternalCallState.RECHAZADA)
        saveCallHistory(cur.callId, cur.visitorName, cur.requestedResidentName, cur.remoteDeviceName, cur.reason, InternalCallState.RECHAZADA, 0)
      }
      "CALL_END" -> {
        val cur = _activeCall.value ?: return
        if (cur.callId != packet.callId) return
        ringTimeoutJob?.cancel()
        durationTickerJob?.cancel()
        audioEngine.stopPlayback()
        audioStreamer.stopDuplex()
        val finalState = if (cur.state == InternalCallState.SIN_RESPUESTA) InternalCallState.SIN_RESPUESTA else InternalCallState.FINALIZADA
        _activeCall.value = cur.copy(state = finalState)
        saveCallHistory(cur.callId, cur.visitorName, cur.requestedResidentName, cur.remoteDeviceName, cur.reason, finalState, cur.elapsedSeconds)
      }
      "CALL_PLAY_AUDIO" -> {
        val clip = repository.getAllAudioClipsOnce().firstOrNull { it.title.equals(packet.body, ignoreCase = true) }
        if (clip != null) audioEngine.playClip(clip)
      }
    }
  }

  fun acceptIncomingCall(scope: CoroutineScope, localUdpPort: Int) {
    val cur = _activeCall.value ?: return
    ringTimeoutJob?.cancel()
    audioEngine.stopPlayback()
    _activeCall.value = cur.copy(state = InternalCallState.CONECTANDO)
    scope.launch {
      wifiMesh.sendPacket(cur.remoteIp, cur.remotePort, "CALL_ACCEPT", "Aceptada", "Canal de voz abierto", callId = cur.callId)
      audioStreamer.startDuplex(scope, localUdpPort, cur.remoteIp, cur.remoteUdpPort)
      _activeCall.value = _activeCall.value?.copy(state = InternalCallState.CONECTADA)
      startDurationTicker(scope)
    }
  }

  fun rejectIncomingCall(scope: CoroutineScope) {
    val cur = _activeCall.value ?: return
    ringTimeoutJob?.cancel()
    audioEngine.stopPlayback()
    audioStreamer.stopDuplex()
    _activeCall.value = cur.copy(state = InternalCallState.RECHAZADA)
    scope.launch {
      wifiMesh.sendPacket(cur.remoteIp, cur.remotePort, "CALL_REJECT", "Rechazada", "No disponible ahora", callId = cur.callId)
      saveCallHistory(cur.callId, cur.visitorName, cur.requestedResidentName, cur.remoteDeviceName, cur.reason, InternalCallState.RECHAZADA, 0)
    }
  }

  fun endCall(scope: CoroutineScope) {
    val cur = _activeCall.value ?: return
    ringTimeoutJob?.cancel()
    durationTickerJob?.cancel()
    audioEngine.stopPlayback()
    audioStreamer.stopDuplex()
    _activeCall.value = cur.copy(state = InternalCallState.FINALIZADA)
    scope.launch {
      if (cur.remoteIp.isNotBlank()) {
        wifiMesh.sendPacket(cur.remoteIp, cur.remotePort, "CALL_END", "Finalizada", "Comunicación cerrada", callId = cur.callId)
      }
      saveCallHistory(cur.callId, cur.visitorName, cur.requestedResidentName, cur.remoteDeviceName, cur.reason, InternalCallState.FINALIZADA, cur.elapsedSeconds)
    }
  }

  fun dismissCallOverlay() {
    val st = _activeCall.value?.state
    if (st == InternalCallState.FINALIZADA || st == InternalCallState.RECHAZADA ||
      st == InternalCallState.SIN_RESPUESTA || st == InternalCallState.DISPOSITIVO_DESCONECTADO) {
      _activeCall.value = null
    }
  }

  fun toggleMute() = audioStreamer.setMuted(!audioStreamer.isMuted.value)
  fun toggleSpeaker() = audioStreamer.setSpeakerphone(!audioStreamer.isSpeakerOn.value)

  fun playClipInCall(scope: CoroutineScope, clipTitle: String, localClipId: Long?) {
    scope.launch {
      val cur = _activeCall.value
      if (cur != null && cur.remoteIp.isNotBlank()) {
        wifiMesh.sendPacket(cur.remoteIp, cur.remotePort, "CALL_PLAY_AUDIO", "Audio asociado", clipTitle, callId = cur.callId)
      }
      val clip = localClipId?.let { repository.getAudioClip(it) }
      if (clip != null) audioEngine.playClip(clip)
    }
  }

  private fun startDurationTicker(scope: CoroutineScope) {
    durationTickerJob?.cancel()
    durationTickerJob = scope.launch {
      while (isActive) {
        delay(1000L)
        val cur = _activeCall.value ?: break
        if (cur.state != InternalCallState.CONECTADA) break
        _activeCall.value = cur.copy(elapsedSeconds = cur.elapsedSeconds + 1)
      }
    }
  }

  private suspend fun saveCallHistory(
    callId: String,
    visitor: String,
    resident: String,
    device: String,
    reason: String,
    state: InternalCallState,
    durationSec: Int
  ) {
    repository.saveCallRecord(
      CallRecordEntity(
        callId = callId,
        visitorName = visitor,
        requestedResidentName = resident,
        targetDeviceName = device,
        reason = reason,
        finalState = state,
        durationSeconds = durationSec
      )
    )
  }
}
