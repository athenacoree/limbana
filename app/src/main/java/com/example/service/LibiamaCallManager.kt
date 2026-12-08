package com.example.service

import android.content.Context
import android.content.Intent
import com.example.data.db.CallRecordEntity
import com.example.data.db.ConnectedDeviceEntity
import com.example.data.db.PendingDeviceMessageEntity
import com.example.data.db.ResidentEntity
import com.example.data.model.CommPreference
import com.example.data.model.EventCategory
import com.example.data.model.EventSeverity
import com.example.data.model.InternalCallState
import com.example.data.model.NotificationOrigin
import com.example.data.model.NotificationPriority
import com.example.data.preferences.HubPreferencesRepository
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
  val callNonce: String,
  val episodeId: String = "",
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
  private val prefs: HubPreferencesRepository,
  private val wifiMesh: LocalWifiMeshManager,
  private val audioEngine: AudioLibraryEngine,
  private val audioStreamer: LocalCallAudioStreamer,
  private val telephony: TelephonySmsController,
  private val captureCoordinator: AudioCaptureCoordinator
) {
  private val _activeCall = MutableStateFlow<ActiveInternalCall?>(null)
  val activeCall: StateFlow<ActiveInternalCall?> = _activeCall.asStateFlow()

  val isMuted: StateFlow<Boolean> = audioStreamer.isMuted
  val isSpeakerOn: StateFlow<Boolean> = audioStreamer.isSpeakerOn
  val liveWaveLevel: StateFlow<Float> = audioStreamer.liveWaveLevel

  private var ringTimeoutJob: Job? = null
  private var durationTickerJob: Job? = null
  private var boundScope: CoroutineScope? = null

  fun attachWatchdogs(scope: CoroutineScope) {
    boundScope = scope
    LibiamaTelecomBridge.setListener(object : LibiamaTelecomListener {
      override fun onTelecomAnswer(callId: String) {
        scope.launch {
          if (_activeCall.value?.callId == callId) {
            acceptIncomingCall(scope, prefs.getOnce().udpAudioPort)
          }
        }
      }
      override fun onTelecomReject(callId: String) {
        scope.launch {
          if (_activeCall.value?.callId == callId) {
            rejectIncomingCall(scope)
          }
        }
      }
      override fun onTelecomDisconnect(callId: String) {
        scope.launch {
          if (_activeCall.value?.callId == callId) {
            endCall(scope)
          }
        }
      }
    })

    scope.launch {
      audioStreamer.silenceRebindNeeded.collect { callId ->
        val cur = _activeCall.value ?: return@collect
        if (cur.callId == callId && cur.state == InternalCallState.CONECTADA && cur.remoteIp.isNotBlank()) {
          wifiMesh.sendPacket(
            targetIp = cur.remoteIp,
            targetPort = cur.remotePort,
            type = "CALL_REBIND",
            title = "Reconexión UDP",
            body = "Restaurando canal de audio",
            callId = callId,
            callNonce = cur.callNonce
          )
        }
      }
    }
  }

  suspend fun startInternalCall(
    scope: CoroutineScope,
    resident: ResidentEntity,
    visitorName: String,
    reason: String,
    localUdpPort: Int,
    episodeId: String = ""
  ) {
    val cleanVisitor = visitorName.trim().ifBlank { "Visitante en recepción" }
    val cleanReason = reason.trim().ifBlank { "Solicita comunicarse con ${resident.name}" }
    val callId = UUID.randomUUID().toString().take(12)
    val callNonce = UUID.randomUUID().toString().replace("-", "").take(16)

    val devices = repository.getAllDevicesOnce()
    val targetDevice = devices.firstOrNull { dev ->
      !dev.isHub && dev.isAuthorized && (
        (resident.linkedDeviceName.isNotBlank() && dev.deviceName.contains(resident.linkedDeviceName, ignoreCase = true)) ||
          (resident.linkedDeviceAddress.isNotBlank() && dev.ipAddress == resident.linkedDeviceAddress)
        )
    } ?: devices.firstOrNull { !it.isHub && it.isOnline && it.isAuthorized }
      ?: devices.firstOrNull { !it.isHub && it.isOnline }

    if (targetDevice == null || targetDevice.ipAddress.isBlank()) {
      _activeCall.value = ActiveInternalCall(
        callId = callId,
        callNonce = callNonce,
        episodeId = episodeId,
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
      queueOrSignalSms(resident, cleanVisitor, cleanReason, targetDevice, episodeId)
      saveCallHistory(callId, episodeId, cleanVisitor, resident.name, resident.linkedDeviceName, cleanReason, InternalCallState.DISPOSITIVO_DESCONECTADO, 0)
      return
    }

    captureCoordinator.onCallStarted()
    LibiamaTelecomBridge.reportOutgoingCallToTelecom(context, callId, "${resident.name} (${targetDevice.deviceName})")

    _activeCall.value = ActiveInternalCall(
      callId = callId,
      callNonce = callNonce,
      episodeId = episodeId,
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
      callNonce = callNonce,
      episodeId = episodeId,
      visitorName = cleanVisitor,
      requestedResidentName = resident.name,
      reason = cleanReason
    )

    if (!sent) {
      captureCoordinator.onCallEnded()
      LibiamaTelecomBridge.markTelecomDisconnected(callId, true)
      _activeCall.value = _activeCall.value?.copy(state = InternalCallState.DISPOSITIVO_DESCONECTADO)
      repository.markDeviceOffline(targetDevice.id)
      queueOrSignalSms(resident, cleanVisitor, cleanReason, targetDevice, episodeId)
      saveCallHistory(callId, episodeId, cleanVisitor, resident.name, targetDevice.deviceName, cleanReason, InternalCallState.DISPOSITIVO_DESCONECTADO, 0)
      return
    }

    repository.logEvent(
      EventCategory.LLAMADA,
      EventSeverity.INFO,
      "Llamada interna iniciada",
      "Visitante $cleanVisitor -> ${resident.name} (${targetDevice.deviceName})",
      episodeId
    )

    ringTimeoutJob?.cancel()
    ringTimeoutJob = scope.launch {
      delay(28_000L)
      val cur = _activeCall.value
      if (cur != null && cur.callId == callId && cur.state == InternalCallState.LLAMANDO) {
        _activeCall.value = cur.copy(state = InternalCallState.SIN_RESPUESTA)
        captureCoordinator.onCallEnded()
        LibiamaTelecomBridge.markTelecomDisconnected(callId, false)
        wifiMesh.sendPacket(cur.remoteIp, cur.remotePort, "CALL_END", "Sin respuesta", "Tiempo agotado", callId = callId)
        saveCallHistory(callId, episodeId, cur.visitorName, cur.requestedResidentName, cur.remoteDeviceName, cur.reason, InternalCallState.SIN_RESPUESTA, 0)
        repository.logEvent(EventCategory.LLAMADA, EventSeverity.ALERTA, "Llamada sin respuesta", "${resident.name} no respondió en 28s", episodeId)
      }
    }
  }

  private suspend fun queueOrSignalSms(
    resident: ResidentEntity,
    visitorName: String,
    reason: String,
    targetDevice: ConnectedDeviceEntity?,
    episodeId: String
  ) {
    if (targetDevice != null && targetDevice.ipAddress.isNotBlank()) {
      repository.enqueuePendingMessage(
        PendingDeviceMessageEntity(
          messageUuid = UUID.randomUUID().toString().take(12),
          episodeId = episodeId,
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
      telephony.hasSimReady()
    ) {
      val smsRes = telephony.sendSmsOrFallback(
        resident.phoneNumber,
        "LIBIAMA Aviso: $visitorName busca a ${resident.name} ($reason). Tu dispositivo está fuera de red local."
      )
      repository.logEvent(EventCategory.SMS, EventSeverity.INFO, "Señalización SMS enviada", smsRes.message, episodeId)
    }
  }

  suspend fun handleIncomingSignaling(scope: CoroutineScope, packet: LocalMeshPacket, localUdpPort: Int) {
    val settings = prefs.getOnce()
    when (packet.type) {
      "CALL_INVITE" -> {
        val residents = repository.getAllResidentsOnce()
        val matchedRes = residents.firstOrNull { it.name.equals(packet.requestedResidentName, ignoreCase = true) }
        val activeNonce = packet.callNonce.ifBlank { packet.callId }

        captureCoordinator.onCallStarted()
        _activeCall.value = ActiveInternalCall(
          callId = packet.callId,
          callNonce = activeNonce,
          episodeId = packet.episodeId,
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
        LibiamaTelecomBridge.reportIncomingCallToTelecom(context, packet.callId, "${packet.visitorName} -> ${packet.requestedResidentName}")

        NotificationHelper.dispatchUnified(
          context = context,
          repository = repository,
          origin = NotificationOrigin.LLAMADA,
          priority = NotificationPriority.URGENTE,
          title = "Llamada interna — ${packet.requestedResidentName}",
          body = "Visita en recepción solicita hablar",
          sensitiveBody = "${packet.visitorName}: ${packet.reason}",
          targetResidentId = matchedRes?.id,
          targetDeviceName = settings.nodeName,
          episodeId = packet.episodeId,
          callId = packet.callId,
          targetRoute = "comunicacion",
          hideDetailsOnLockscreen = settings.lockScreenPrivacyHideDetails
        )

        NotificationHelper.postIncomingCallNotification(
          context = context,
          callId = packet.callId,
          visitorName = packet.visitorName.ifBlank { "Visitante" },
          requestedResidentName = packet.requestedResidentName.ifBlank { packet.senderName },
          reason = packet.reason.ifBlank { packet.body },
          episodeId = packet.episodeId,
          hideDetailsOnLockscreen = settings.lockScreenPrivacyHideDetails
        )

        // Attempt direct launch when app is in foreground or device allows it
        runCatching {
          val actIntent = Intent(context, IncomingCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(NotificationHelper.EXTRA_CALL_ID, packet.callId)
            putExtra(NotificationHelper.EXTRA_EPISODE_ID, packet.episodeId)
          }
          context.startActivity(actIntent)
        }

        wifiMesh.sendPacket(packet.senderIp, packet.senderPort, "CALL_RINGING", "Sonando", "Timbre activo", callId = packet.callId)
      }

      "CALL_ACCEPT" -> {
        val cur = _activeCall.value ?: return
        if (cur.callId != packet.callId) return
        ringTimeoutJob?.cancel()
        audioEngine.stopPlayback()
        _activeCall.value = cur.copy(state = InternalCallState.CONECTANDO, remoteIp = packet.senderIp, remoteUdpPort = packet.udpAudioPort)
        audioStreamer.startDuplex(
          scope = scope,
          localUdpPort = localUdpPort,
          remoteIp = packet.senderIp,
          remoteUdpPort = packet.udpAudioPort,
          homeToken = settings.homeAuthToken,
          callId = cur.callId,
          callNonce = cur.callNonce
        )
        LibiamaTelecomBridge.markTelecomActive(cur.callId)
        _activeCall.value = _activeCall.value?.copy(state = InternalCallState.CONECTADA)
        startDurationTicker(scope)
      }

      "CALL_REBIND" -> {
        val cur = _activeCall.value ?: return
        if (cur.callId != packet.callId || cur.state != InternalCallState.CONECTADA) return
        audioStreamer.updateRemoteEndpoint(packet.senderIp, packet.udpAudioPort)
        _activeCall.value = cur.copy(remoteIp = packet.senderIp, remoteUdpPort = packet.udpAudioPort)
        repository.logEvent(EventCategory.LLAMADA, EventSeverity.INFO, "Canal UDP reajustado", "Nuevo destino ${packet.senderIp}:${packet.udpAudioPort}", cur.episodeId)
      }

      "CALL_REJECT" -> {
        val cur = _activeCall.value ?: return
        if (cur.callId != packet.callId) return
        ringTimeoutJob?.cancel()
        audioEngine.stopPlayback()
        audioStreamer.stopDuplex()
        captureCoordinator.onCallEnded()
        LibiamaTelecomBridge.markTelecomDisconnected(cur.callId, false)
        NotificationHelper.cancelCallNotification(context, cur.callId)
        _activeCall.value = cur.copy(state = InternalCallState.RECHAZADA)
        saveCallHistory(cur.callId, cur.episodeId, cur.visitorName, cur.requestedResidentName, cur.remoteDeviceName, cur.reason, InternalCallState.RECHAZADA, 0)
      }

      "CALL_END" -> {
        val cur = _activeCall.value ?: return
        if (cur.callId != packet.callId) return
        ringTimeoutJob?.cancel()
        durationTickerJob?.cancel()
        audioEngine.stopPlayback()
        audioStreamer.stopDuplex()
        captureCoordinator.onCallEnded()
        LibiamaTelecomBridge.markTelecomDisconnected(cur.callId, false)
        NotificationHelper.cancelCallNotification(context, cur.callId)
        val finalState = if (cur.state == InternalCallState.SIN_RESPUESTA) InternalCallState.SIN_RESPUESTA else InternalCallState.FINALIZADA
        _activeCall.value = cur.copy(state = finalState)
        saveCallHistory(cur.callId, cur.episodeId, cur.visitorName, cur.requestedResidentName, cur.remoteDeviceName, cur.reason, finalState, cur.elapsedSeconds)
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
    NotificationHelper.cancelCallNotification(context, cur.callId)
    _activeCall.value = cur.copy(state = InternalCallState.CONECTANDO)
    scope.launch {
      val settings = prefs.getOnce()
      wifiMesh.sendPacket(
        targetIp = cur.remoteIp,
        targetPort = cur.remotePort,
        type = "CALL_ACCEPT",
        title = "Aceptada",
        body = "Canal de voz AES-GCM abierto",
        callId = cur.callId,
        callNonce = cur.callNonce
      )
      audioStreamer.startDuplex(
        scope = scope,
        localUdpPort = localUdpPort,
        remoteIp = cur.remoteIp,
        remoteUdpPort = cur.remoteUdpPort,
        homeToken = settings.homeAuthToken,
        callId = cur.callId,
        callNonce = cur.callNonce
      )
      LibiamaTelecomBridge.markTelecomActive(cur.callId)
      _activeCall.value = _activeCall.value?.copy(state = InternalCallState.CONECTADA)
      startDurationTicker(scope)
    }
  }

  fun rejectIncomingCall(scope: CoroutineScope) {
    val cur = _activeCall.value ?: return
    ringTimeoutJob?.cancel()
    audioEngine.stopPlayback()
    audioStreamer.stopDuplex()
    captureCoordinator.onCallEnded()
    LibiamaTelecomBridge.markTelecomDisconnected(cur.callId, true)
    NotificationHelper.cancelCallNotification(context, cur.callId)
    _activeCall.value = cur.copy(state = InternalCallState.RECHAZADA)
    scope.launch {
      wifiMesh.sendPacket(cur.remoteIp, cur.remotePort, "CALL_REJECT", "Rechazada", "No disponible ahora", callId = cur.callId)
      saveCallHistory(cur.callId, cur.episodeId, cur.visitorName, cur.requestedResidentName, cur.remoteDeviceName, cur.reason, InternalCallState.RECHAZADA, 0)
    }
  }

  fun endCall(scope: CoroutineScope) {
    val cur = _activeCall.value ?: return
    ringTimeoutJob?.cancel()
    durationTickerJob?.cancel()
    audioEngine.stopPlayback()
    audioStreamer.stopDuplex()
    captureCoordinator.onCallEnded()
    LibiamaTelecomBridge.markTelecomDisconnected(cur.callId, true)
    NotificationHelper.cancelCallNotification(context, cur.callId)
    _activeCall.value = cur.copy(state = InternalCallState.FINALIZADA)
    scope.launch {
      if (cur.remoteIp.isNotBlank()) {
        wifiMesh.sendPacket(cur.remoteIp, cur.remotePort, "CALL_END", "Finalizada", "Comunicación cerrada", callId = cur.callId)
      }
      saveCallHistory(cur.callId, cur.episodeId, cur.visitorName, cur.requestedResidentName, cur.remoteDeviceName, cur.reason, InternalCallState.FINALIZADA, cur.elapsedSeconds)
    }
  }

  fun dismissCallOverlay() {
    val st = _activeCall.value?.state
    if (st == InternalCallState.FINALIZADA || st == InternalCallState.RECHAZADA ||
      st == InternalCallState.SIN_RESPUESTA || st == InternalCallState.DISPOSITIVO_DESCONECTADO
    ) {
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
    episodeId: String,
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
        episodeId = episodeId,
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
