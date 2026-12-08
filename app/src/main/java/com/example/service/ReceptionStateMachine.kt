package com.example.service

import com.example.data.db.AudioClipEntity
import com.example.data.db.ConversationTurnEntity
import com.example.data.db.ResidentEntity
import com.example.data.db.VisitEpisodeEntity
import com.example.data.db.VisitorMessageEntity
import com.example.data.model.AudioSituation
import com.example.data.model.AvailabilityStatus
import com.example.data.model.DeliveryState
import com.example.data.model.EventCategory
import com.example.data.model.EventSeverity
import com.example.data.model.HomeMode
import com.example.data.model.NotificationOrigin
import com.example.data.model.NotificationPriority
import com.example.data.model.ReceptionEpisodeState
import com.example.data.model.VisitorIntent
import com.example.data.preferences.HubPreferencesRepository
import com.example.data.repository.LibiamaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.UUID

interface ReceptionHostBridge {
  suspend fun dispatchEpisodeNotification(
    origin: NotificationOrigin,
    priority: NotificationPriority,
    title: String,
    body: String,
    sensitiveBody: String,
    targetResident: ResidentEntity?,
    episodeId: String,
    startInternalCallIfOnline: Boolean
  ): DeliveryState

  suspend fun onEpisodeAutomationEvent(
    trigger: com.example.data.model.AutomationTrigger,
    episode: VisitEpisodeEntity
  )

  fun hasWifiConnectivity(): Boolean
  fun isHubBusyWithCall(): Boolean
}

/**
 * 15-state automatic receptionist state machine.
 * Coordinates knock/VAD -> human pre-recorded audio prompt -> Android-first ASR conversation turn ->
 * Spanish NLU -> resident availability/schedule -> notification & internal call -> automatic mailbox capture.
 */
class ReceptionStateMachine(
  private val repository: LibiamaRepository,
  private val prefs: HubPreferencesRepository,
  private val audioEngine: AudioLibraryEngine,
  private val asrEngine: EmbeddedVoskAsrEngine,
  private val speakerEngine: SpeakerProfileEngine,
  private val hostBridge: ReceptionHostBridge
) {
  private val _currentEpisode = MutableStateFlow<VisitEpisodeEntity?>(null)
  val currentEpisode: StateFlow<VisitEpisodeEntity?> = _currentEpisode.asStateFlow()

  private val _awaitingAudioConsentEpisodeId = MutableStateFlow<String?>(null)
  val awaitingAudioConsentEpisodeId: StateFlow<String?> = _awaitingAudioConsentEpisodeId.asStateFlow()

  private val _missingHumanSituation = MutableStateFlow<AudioSituation?>(null)
  val missingHumanSituation: StateFlow<AudioSituation?> = _missingHumanSituation.asStateFlow()

  private val _lastResponseConfirmation = MutableStateFlow<String?>(null)
  val lastResponseConfirmation: StateFlow<String?> = _lastResponseConfirmation.asStateFlow()

  private var listenFollowUpJob: Job? = null
  private var waitingTimeoutJob: Job? = null
  private var clarificationAttempts = 0
  private var lastEpisodeCompletedAtMs = 0L

  suspend fun onSpeechTriggered(scope: CoroutineScope, event: SpeechOnsetEvent) {
    val active = _currentEpisode.value
    if (active != null && isEpisodeActive(active.state)) {
      return
    }
    if (System.currentTimeMillis() - lastEpisodeCompletedAtMs < 6500L) {
      return
    }
    if (hostBridge.isHubBusyWithCall()) {
      _lastResponseConfirmation.value = "Voz captada mientras estás en llamada interna"
      return
    }

    clarificationAttempts = 0
    _awaitingAudioConsentEpisodeId.value = null
    val episodeId = newEpisodeId()
    val settings = prefs.getOnce()

    val detectedEp = VisitEpisodeEntity(
      episodeId = episodeId,
      state = ReceptionEpisodeState.LISTENING,
      reasonSummary = "Voz captada automáticamente — escuchando...",
      decisionTrace = "Inicio automático por detección vocal VAD (RMS ${"%.3f".format(event.rmsLevel)})"
    )
    persistEpisode(detectedEp)
    repository.logEvent(
      EventCategory.RECEPCION,
      EventSeverity.INFO,
      "Voz detectada automáticamente",
      "Se abrió un turno de conversación automática al detectar habla (silencio natural + límite de seguridad).",
      episodeId
    )
    _lastResponseConfirmation.value = "Escuchando tu voz… puedes hablar con naturalidad."
    hostBridge.onEpisodeAutomationEvent(com.example.data.model.AutomationTrigger.VISITA_DETECTADA, detectedEp)

    // A voice onset is treated as a visitor arrival too: greet first, then listen for
    // the visitor's request. This gives people who say "hola/buenas" a spoken response.
    val greetingSituation = if (settings.homeMode == HomeMode.NOCTURNO) {
      AudioSituation.NOCTURNO
    } else {
      AudioSituation.SALUDO_INICIAL
    }
    val greetingClip = playHumanSituation(greetingSituation, episodeId)
    val greetingEp = detectedEp.copy(
      state = ReceptionEpisodeState.GREETING_PLAYING,
      playedSituation = greetingSituation,
      playedClipTitle = greetingClip?.title ?: missingLabel(greetingSituation),
      updatedAtMillis = System.currentTimeMillis()
    )
    persistEpisode(greetingEp)
    addTurn(
      episodeId,
      "LIBIAMA",
      greetingClip?.title ?: greetingSituation.suggestedScript,
      decisionReason = "Bienvenida automática tras detectar voz",
      situation = greetingSituation
    )
    _lastResponseConfirmation.value = "Voz detectada → ${greetingClip?.title ?: greetingSituation.suggestedScript}"

    if (settings.voiceRecognitionEnabled) {
      listenFollowUpJob?.cancel()
      listenFollowUpJob = scope.launch {
        val waitMs = if (greetingClip != null) {
          ((greetingClip.durationSeconds).coerceIn(1, 5) * 1000L) + 350L
        } else {
          150L
        }
        delay(waitMs)
        beginListeningTurn(scope, episodeId)
      }
    } else {
      val notifyState = hostBridge.dispatchEpisodeNotification(
        origin = NotificationOrigin.RECEPCION,
        priority = NotificationPriority.ALTA,
        title = "Voz detectada en puerta",
        body = "Alguien habló cerca del centro LIBIAMA.",
        sensitiveBody = "Actividad vocal detectada en recepción automática.",
        targetResident = null,
        episodeId = episodeId,
        startInternalCallIfOnline = false
      )
      persistEpisode(
        greetingEp.copy(
          state = ReceptionEpisodeState.WAITING_FOR_RESIDENT,
          residentNotifyState = notifyState,
          updatedAtMillis = System.currentTimeMillis()
        )
      )
    }
  }

  /**
   * Starts a listening episode immediately when requested from UI, bypassing post-episode cooldown.
   */
  suspend fun startManualListeningEpisode(scope: CoroutineScope) {
    lastEpisodeCompletedAtMs = 0L
    val active = _currentEpisode.value
    if (active != null && isEpisodeActive(active.state)) {
      beginListeningTurn(scope, active.episodeId)
    } else {
      onSpeechTriggered(scope, SpeechOnsetEvent(rmsLevel = 0.05f, zcrHz = 160f))
    }
  }

  suspend fun onKnockTriggered(scope: CoroutineScope, event: KnockEvent) {
    val active = _currentEpisode.value
    if (active != null && isEpisodeActive(active.state)) {
      // Cluster repeated knocks into the active episode rather than restarting from scratch
      val updated = active.copy(
        knockCount = active.knockCount + event.knockCount.coerceAtLeast(1),
        updatedAtMillis = System.currentTimeMillis()
      )
      persistEpisode(updated)
      return
    }

    if (hostBridge.isHubBusyWithCall()) {
      val busyId = newEpisodeId()
      val played = playHumanSituation(AudioSituation.CENTRO_NO_DISPONIBLE, busyId)
      val ep = VisitEpisodeEntity(
        episodeId = busyId,
        state = ReceptionEpisodeState.NEEDS_ATTENTION,
        reasonSummary = "Visita detectada mientras el centro estaba en llamada",
        playedSituation = AudioSituation.CENTRO_NO_DISPONIBLE,
        playedClipTitle = played?.title ?: missingLabel(AudioSituation.CENTRO_NO_DISPONIBLE),
        knockCount = event.knockCount.coerceAtLeast(1),
        needsAttention = true,
        decisionTrace = "Centro ocupado en llamada activa"
      )
      persistEpisode(ep)
      addTurn(busyId, "SISTEMA", "Visita detectada durante llamada activa", decisionReason = "Centro ocupado", situation = AudioSituation.CENTRO_NO_DISPONIBLE)
      _lastResponseConfirmation.value = "Centro ocupado en llamada → aviso registrado"
      return
    }

    clarificationAttempts = 0
    _awaitingAudioConsentEpisodeId.value = null
    val episodeId = newEpisodeId()
    val settings = prefs.getOnce()

    val detectedEp = VisitEpisodeEntity(
      episodeId = episodeId,
      state = ReceptionEpisodeState.VISIT_DETECTED,
      reasonSummary = "Golpe detectado (${event.knockCount}x)",
      knockCount = event.knockCount.coerceAtLeast(1),
      decisionTrace = "Golpe acústico confirmado (crest ${"%.1f".format(event.crestFactor)})"
    )
    persistEpisode(detectedEp)
    repository.logEvent(
      EventCategory.RECEPCION,
      EventSeverity.ALERTA,
      "Visita detectada en puerta",
      "Golpe ${event.knockCount}x captado por micrófono.",
      episodeId
    )
    hostBridge.onEpisodeAutomationEvent(com.example.data.model.AutomationTrigger.VISITA_DETECTADA, detectedEp)

    val greetingSituation = if (settings.homeMode == HomeMode.NOCTURNO) {
      AudioSituation.NOCTURNO
    } else {
      AudioSituation.SALUDO_INICIAL
    }
    val greetingClip = playHumanSituation(greetingSituation, episodeId)
    val greetingEp = detectedEp.copy(
      state = ReceptionEpisodeState.GREETING_PLAYING,
      playedSituation = greetingSituation,
      playedClipTitle = greetingClip?.title ?: missingLabel(greetingSituation),
      updatedAtMillis = System.currentTimeMillis()
    )
    persistEpisode(greetingEp)
    addTurn(
      episodeId,
      "LIBIAMA",
      greetingClip?.title ?: greetingSituation.suggestedScript,
      decisionReason = "Saludo automático tras golpe",
      situation = greetingSituation
    )
    _lastResponseConfirmation.value = "Golpe detectado → ${greetingClip?.title ?: greetingSituation.suggestedScript}"

    if (settings.voiceRecognitionEnabled) {
      // Wait briefly so the greeting audio finishes before opening ASR listening window
      listenFollowUpJob?.cancel()
      listenFollowUpJob = scope.launch {
        val waitMs = if (greetingClip != null) {
          ((greetingClip.durationSeconds).coerceIn(1, 5) * 1000L) + 350L
        } else {
          150L
        }
        delay(waitMs)
        beginListeningTurn(scope, episodeId)
      }
    } else {
      val notifyState = hostBridge.dispatchEpisodeNotification(
        origin = NotificationOrigin.RECEPCION,
        priority = NotificationPriority.ALTA,
        title = "Visita en puerta (solo golpe)",
        body = "Golpe detectado en recepción. Reconocimiento de voz desactivado.",
        sensitiveBody = "Golpe ${event.knockCount}x detectado sin ASR activo.",
        targetResident = null,
        episodeId = episodeId,
        startInternalCallIfOnline = false
      )
      persistEpisode(
        greetingEp.copy(
          state = ReceptionEpisodeState.WAITING_FOR_RESIDENT,
          residentNotifyState = notifyState,
          updatedAtMillis = System.currentTimeMillis()
        )
      )
    }
  }

  fun beginListeningTurn(scope: CoroutineScope, episodeId: String? = null) {
    val ep = episodeId?.let { if (_currentEpisode.value?.episodeId == it) _currentEpisode.value else null }
      ?: _currentEpisode.value
      ?: return

    scope.launch {
      val settings = prefs.getOnce()
      val listeningEp = ep.copy(
        state = ReceptionEpisodeState.LISTENING,
        updatedAtMillis = System.currentTimeMillis()
      )
      persistEpisode(listeningEp)
      _lastResponseConfirmation.value = "Escuchando respuesta… puedes continuar hablando."

      asrEngine.startListeningWindow(
        scope = scope,
        timeoutSeconds = settings.receptionListenTimeoutSeconds,
        preferLightweight = !settings.voiceRecognitionEnabled
      ) { asrResult ->
        scope.launch {
          processAsrResult(scope, listeningEp.episodeId, asrResult)
        }
      }
    }
  }

  suspend fun submitManualVisitorTranscript(
    scope: CoroutineScope,
    transcript: String,
    sourceLabel: String = "Diagnóstico / Entrada manual"
  ) {
    val active = _currentEpisode.value?.takeIf { isEpisodeActive(it.state) }
      ?: VisitEpisodeEntity(
        episodeId = newEpisodeId(),
        state = ReceptionEpisodeState.LISTENING,
        decisionTrace = sourceLabel
      ).also { persistEpisode(it) }

    processAsrResult(
      scope = scope,
      episodeId = active.episodeId,
      asrResult = AsrCaptureResult(
        transcript = transcript,
        asrConfidence = 1.0f,
        modeUsed = AsrEngineMode.VOSK_OFFLINE,
        statusReason = sourceLabel,
        voiceDetectedInWindow = true
      )
    )
  }

  private suspend fun processAsrResult(
    scope: CoroutineScope,
    episodeId: String,
    asrResult: AsrCaptureResult
  ) {
    val current = _currentEpisode.value?.takeIf { it.episodeId == episodeId } ?: return
    val settings = prefs.getOnce()

    // Lightweight acoustic VAD fallback (no Vosk/Android text transcript available): always respond & notify clearly
    if (asrResult.modeUsed == AsrEngineMode.LIGHTWEIGHT_FALLBACK && asrResult.transcript.isBlank()) {
      val heard = asrResult.voiceDetectedInWindow
      val title = if (heard) "Voz captada en recepción" else "Visita en recepción"
      val body = if (heard) {
        "Se detectó habla en recepción, pero no se obtuvo texto claro. La visita queda pendiente de atención."
      } else {
        "Turno de escucha completado. ${asrResult.statusReason}"
      }
      val notifyState = hostBridge.dispatchEpisodeNotification(
        origin = NotificationOrigin.RECEPCION,
        priority = NotificationPriority.ALTA,
        title = title,
        body = body,
        sensitiveBody = "Recepción automática (${asrResult.statusReason}).",
        targetResident = null,
        episodeId = episodeId,
        startInternalCallIfOnline = false
      )
      val responseSit = if (heard) AudioSituation.ESPERA_RESPUESTA else AudioSituation.ERROR_RECONOCIMIENTO
      val playedClip = playHumanSituation(responseSit, episodeId)
      val nextEp = current.copy(
        state = ReceptionEpisodeState.WAITING_FOR_RESIDENT,
        reasonSummary = body,
        playedSituation = responseSit,
        playedClipTitle = playedClip?.title ?: missingLabel(responseSit),
        residentNotifyState = notifyState,
        decisionTrace = asrResult.statusReason,
        updatedAtMillis = System.currentTimeMillis()
      )
      persistEpisode(nextEp)
      addTurn(episodeId, "SISTEMA", asrResult.statusReason, decisionReason = "Escucha completada y hogar notificado", situation = responseSit)
      _lastResponseConfirmation.value = if (heard) {
        "Voz detectada → ${playedClip?.title ?: responseSit.suggestedScript} (${notifyState.label})"
      } else {
        "Espera finalizada → Aviso enviado (${notifyState.label})"
      }
      scheduleAutoMailboxTimeout(scope, episodeId)
      return
    }

    val understandingEp = current.copy(
      state = ReceptionEpisodeState.UNDERSTANDING,
      asrConfidence = asrResult.asrConfidence,
      updatedAtMillis = System.currentTimeMillis()
    )
    persistEpisode(understandingEp)

    val phrases = repository.getEnabledPhrases()
    val residents = repository.getAllResidentsOnce()
    val parsed = IntentEntityParser.parse(asrResult.transcript, phrases, residents)

    // Optional experimental MFCC only when explicitly enabled
    var speakerNote = ""
    if (settings.experimentalSpeakerIdEnabled) {
      val profiles = repository.getVoiceProfilesOnce()
      val sample = speakerEngine.captureExperimentalSample(scope, 1600L)
      val speakerRes = speakerEngine.identifyExperimentalSpeaker(sample, profiles, featureEnabled = true)
      if (speakerRes.isKnownSpeaker && speakerRes.matchedResidentName != null) {
        speakerNote = speakerRes.advisoryNote
      }
    }

    addTurn(
      episodeId = episodeId,
      speakerRole = "VISITANTE",
      rawTranscript = asrResult.transcript.ifBlank { "(sin audio legible)" },
      detectedIntent = parsed.intent.label,
      resolvedEntity = parsed.requestedResident?.name ?: "",
      decisionReason = listOfNotNull(parsed.decisionReason, speakerNote.takeIf { it.isNotBlank() }).joinToString(" • ")
    )

    val visitorName = parsed.visitorName ?: understandingEp.visitorName
    val visitorSource = if (parsed.visitorName != null) "Dicho por el visitante" else understandingEp.visitorNameSource

    if ((parsed.intent == VisitorIntent.NO_ENTENDIDO || parsed.needsResidentClarification) &&
      clarificationAttempts < settings.maxClarificationRetries
    ) {
      clarificationAttempts++
      val clarifySituation = if (parsed.needsResidentClarification) {
        AudioSituation.PREGUNTAR_A_QUIEN_BUSCA
      } else {
        AudioSituation.SOLICITAR_REPETICION
      }
      val clip = playHumanSituation(clarifySituation, episodeId)
      val clarifyEp = understandingEp.copy(
        state = ReceptionEpisodeState.ASKING_CLARIFICATION,
        visitorName = visitorName,
        visitorNameSource = visitorSource,
        detectedIntent = parsed.intent,
        intentConfidence = parsed.intentConfidence,
        entityConfidence = parsed.entityConfidence,
        playedSituation = clarifySituation,
        playedClipTitle = clip?.title ?: missingLabel(clarifySituation),
        reasonSummary = if (parsed.needsResidentClarification) {
          "Varios nombres parecidos: ${parsed.ambiguousResidents.joinToString(", ") { it.name }}"
        } else {
          "Pidiendo que repita más despacio (intento $clarificationAttempts)"
        },
        decisionTrace = parsed.decisionReason,
        updatedAtMillis = System.currentTimeMillis()
      )
      persistEpisode(clarifyEp)
      addTurn(episodeId, "LIBIAMA", clip?.title ?: clarifySituation.suggestedScript, decisionReason = clarifyEp.reasonSummary, situation = clarifySituation)

      listenFollowUpJob?.cancel()
      listenFollowUpJob = scope.launch {
        delay(((clip?.durationSeconds ?: 2).coerceIn(1, 5) * 1000L) + 350L)
        beginListeningTurn(scope, episodeId)
      }
      return
    }

    // Handle intent outcomes deterministically
    var workingEp = understandingEp.copy(
      visitorName = visitorName,
      visitorNameSource = visitorSource,
      requestedResidentId = parsed.requestedResident?.id ?: understandingEp.requestedResidentId,
      requestedResidentName = parsed.requestedResident?.name ?: understandingEp.requestedResidentName,
      detectedIntent = parsed.intent,
      deliveryType = parsed.deliveryType ?: understandingEp.deliveryType,
      intentConfidence = parsed.intentConfidence,
      entityConfidence = parsed.entityConfidence,
      reasonSummary = buildReasonSummary(parsed, understandingEp),
      decisionTrace = parsed.decisionReason,
      updatedAtMillis = System.currentTimeMillis()
    )

    if (parsed.visitorName != null) {
      workingEp = workingEp.copy(state = ReceptionEpisodeState.VISITOR_IDENTIFIED)
      persistEpisode(workingEp)
    }

    val targetResident = parsed.requestedResident
      ?: workingEp.requestedResidentId?.let { id -> residents.firstOrNull { it.id == id } }

    if (targetResident != null) {
      workingEp = workingEp.copy(state = ReceptionEpisodeState.RESIDENT_RESOLVED)
      persistEpisode(workingEp)
      hostBridge.onEpisodeAutomationEvent(com.example.data.model.AutomationTrigger.FAMILIAR_RESUELTO, workingEp)
    }
    hostBridge.onEpisodeAutomationEvent(com.example.data.model.AutomationTrigger.INTENCION_CLASIFICADA, workingEp)

    when (parsed.intent) {
      VisitorIntent.DESPEDIDA -> {
        val clip = playHumanSituation(AudioSituation.DESPEDIDA, episodeId)
        val done = workingEp.copy(
          state = ReceptionEpisodeState.VISIT_COMPLETED,
          playedSituation = AudioSituation.DESPEDIDA,
          playedClipTitle = clip?.title ?: missingLabel(AudioSituation.DESPEDIDA),
          updatedAtMillis = System.currentTimeMillis()
        )
        persistEpisode(done)
        lastEpisodeCompletedAtMs = System.currentTimeMillis()
        addTurn(episodeId, "LIBIAMA", clip?.title ?: AudioSituation.DESPEDIDA.suggestedScript, decisionReason = "Cierre cordial", situation = AudioSituation.DESPEDIDA)
        _lastResponseConfirmation.value = "Despedida → ${clip?.title ?: AudioSituation.DESPEDIDA.suggestedScript}"
        hostBridge.onEpisodeAutomationEvent(com.example.data.model.AutomationTrigger.VISITA_FINALIZADA, done)
      }

      VisitorIntent.DEJAR_MENSAJE, VisitorIntent.RECHAZAR_ESPERA -> {
        val msgBody = parsed.extractedMessageBody ?: asrResult.transcript.ifBlank { workingEp.reasonSummary }
        val savedClip = playHumanSituation(AudioSituation.MENSAJE_REGISTRADO, episodeId)
        val savedMsg = VisitorMessageEntity(
          episodeId = episodeId,
          visitorName = workingEp.visitorName,
          requestedResidentName = workingEp.requestedResidentName,
          intentName = parsed.intent.label,
          deliveryType = workingEp.deliveryType,
          noteText = msgBody,
          recordingConsentGiven = false,
          fieldConfidenceNote = "Automático (${asrResult.modeUsed.label})"
        )
        repository.saveVisitorMessage(savedMsg)
        val notifyState = hostBridge.dispatchEpisodeNotification(
          origin = NotificationOrigin.RECEPCION,
          priority = NotificationPriority.NORMAL,
          title = "Nuevo recado en buzón (${workingEp.visitorName})",
          body = "Para ${workingEp.requestedResidentName}: \"$msgBody\"",
          sensitiveBody = "Mensaje automático de ${workingEp.visitorName}: \"$msgBody\"",
          targetResident = targetResident,
          episodeId = episodeId,
          startInternalCallIfOnline = false
        )
        val savedEp = workingEp.copy(
          state = ReceptionEpisodeState.MESSAGE_SAVED,
          dictatedMessage = msgBody,
          playedSituation = AudioSituation.MENSAJE_REGISTRADO,
          playedClipTitle = savedClip?.title ?: missingLabel(AudioSituation.MENSAJE_REGISTRADO),
          residentNotifyState = notifyState,
          updatedAtMillis = System.currentTimeMillis()
        )
        persistEpisode(savedEp)
        lastEpisodeCompletedAtMs = System.currentTimeMillis()
        addTurn(episodeId, "LIBIAMA", savedClip?.title ?: AudioSituation.MENSAJE_REGISTRADO.suggestedScript, decisionReason = "Recado guardado sin intervención manual", situation = AudioSituation.MENSAJE_REGISTRADO)
        _lastResponseConfirmation.value = "Recado guardado → ${savedClip?.title ?: AudioSituation.MENSAJE_REGISTRADO.suggestedScript}"
        hostBridge.onEpisodeAutomationEvent(com.example.data.model.AutomationTrigger.MENSAJE_GUARDADO, savedEp)
      }

      VisitorIntent.SALUDO, VisitorIntent.REPETIR_PREGUNTA -> {
        val promptSit = AudioSituation.PREGUNTAR_NECESIDAD
        val clip = playHumanSituation(promptSit, episodeId)
        val askEp = workingEp.copy(
          state = ReceptionEpisodeState.ASKING_CLARIFICATION,
          playedSituation = promptSit,
          playedClipTitle = clip?.title ?: missingLabel(promptSit),
          updatedAtMillis = System.currentTimeMillis()
        )
        persistEpisode(askEp)
        addTurn(episodeId, "LIBIAMA", clip?.title ?: promptSit.suggestedScript, decisionReason = "Invitar al visitante a indicar motivo", situation = promptSit)
        _lastResponseConfirmation.value = "Saludo oído → preguntando el motivo de la visita."
        listenFollowUpJob?.cancel()
        listenFollowUpJob = scope.launch {
          val waitMs = if (clip != null) ((clip.durationSeconds).coerceIn(1, 5) * 1000L) + 350L else 180L
          delay(waitMs)
          beginListeningTurn(scope, episodeId)
        }
      }

      VisitorIntent.URGENCIA -> {
        val clip = playHumanSituation(AudioSituation.EMERGENCIA, episodeId)
        val notifyState = hostBridge.dispatchEpisodeNotification(
          origin = NotificationOrigin.RECEPCION,
          priority = NotificationPriority.URGENTE,
          title = "URGENCIA en puerta — ${workingEp.visitorName}",
          body = asrResult.transcript,
          sensitiveBody = "Aviso urgente de ${workingEp.visitorName}: ${asrResult.transcript}",
          targetResident = targetResident,
          episodeId = episodeId,
          startInternalCallIfOnline = true
        )
        val urgentEp = workingEp.copy(
          state = ReceptionEpisodeState.NOTIFYING_RESIDENT,
          playedSituation = AudioSituation.EMERGENCIA,
          playedClipTitle = clip?.title ?: missingLabel(AudioSituation.EMERGENCIA),
          residentNotifyState = notifyState,
          needsAttention = true,
          updatedAtMillis = System.currentTimeMillis()
        )
        persistEpisode(urgentEp)
        addTurn(episodeId, "LIBIAMA", clip?.title ?: AudioSituation.EMERGENCIA.suggestedScript, decisionReason = "Escalado urgente", situation = AudioSituation.EMERGENCIA)
        _lastResponseConfirmation.value = "Urgencia notificada (${notifyState.label}) → ${clip?.title ?: AudioSituation.EMERGENCIA.suggestedScript}"
      }

      else -> {
        // SOLICITAR_PERSONA, PREGUNTAR_DISPONIBILIDAD, ENTREGA_PAQUETE, AVISAR_A_PERSONA, SOLICITAR_LLAMADA, SOLICITAR_ESPERA, OTRO_MOTIVO, NO_ENTENDIDO
        val inSchedule = targetResident == null || isWithinSchedule(targetResident)
        val responseSituation = chooseSituationForResidentAndIntent(parsed.intent, targetResident, inSchedule, settings.homeMode)
        val clip = playHumanSituation(responseSituation, episodeId)
        val shouldAutoCall = (parsed.intent == VisitorIntent.SOLICITAR_LLAMADA || parsed.intent == VisitorIntent.SOLICITAR_PERSONA) &&
          targetResident != null &&
          targetResident.availability == AvailabilityStatus.DISPONIBLE &&
          inSchedule

        val priority = if (parsed.intent == VisitorIntent.SOLICITAR_LLAMADA) NotificationPriority.URGENTE else NotificationPriority.ALTA
        val title = when (parsed.intent) {
          VisitorIntent.ENTREGA_PAQUETE -> "Entrega en puerta${workingEp.deliveryType.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""}"
          else -> if (targetResident != null) "Visita para ${targetResident.name}" else "Visita en recepción"
        }
        val notifyState = hostBridge.dispatchEpisodeNotification(
          origin = NotificationOrigin.RECEPCION,
          priority = priority,
          title = title,
          body = "${workingEp.visitorName}: ${workingEp.reasonSummary}",
          sensitiveBody = "${workingEp.visitorName} — \"${asrResult.transcript}\"",
          targetResident = targetResident,
          episodeId = episodeId,
          startInternalCallIfOnline = shouldAutoCall
        )

        // If parcel delivery, also log automatically into mailbox without manual intervention
        if (parsed.intent == VisitorIntent.ENTREGA_PAQUETE) {
          repository.saveVisitorMessage(
            VisitorMessageEntity(
              episodeId = episodeId,
              visitorName = workingEp.visitorName,
              requestedResidentName = workingEp.requestedResidentName,
              intentName = parsed.intent.label,
              deliveryType = workingEp.deliveryType,
              noteText = asrResult.transcript,
              recordingConsentGiven = false,
              fieldConfidenceNote = "Registro automático de entrega"
            )
          )
        }

        val wifiDown = !hostBridge.hasWifiConnectivity()
        val finalNotifyState = if (wifiDown && notifyState == DeliveryState.CREADO) DeliveryState.FALLIDO else notifyState
        val nextState = if (finalNotifyState == DeliveryState.FALLIDO || parsed.intent == VisitorIntent.NO_ENTENDIDO) {
          ReceptionEpisodeState.NEEDS_ATTENTION
        } else {
          ReceptionEpisodeState.WAITING_FOR_RESIDENT
        }

        val updated = workingEp.copy(
          state = nextState,
          playedSituation = responseSituation,
          playedClipTitle = clip?.title ?: missingLabel(responseSituation),
          residentNotifyState = finalNotifyState,
          needsAttention = nextState == ReceptionEpisodeState.NEEDS_ATTENTION,
          updatedAtMillis = System.currentTimeMillis()
        )
        persistEpisode(updated)
        addTurn(episodeId, "LIBIAMA", clip?.title ?: responseSituation.suggestedScript, decisionReason = "Respuesta automática (${responseSituation.label})", situation = responseSituation)
        val heardSnippet = asrResult.transcript.trim().take(48)
        _lastResponseConfirmation.value = if (heardSnippet.isNotBlank()) {
          "Oído: \"$heardSnippet\" → ${clip?.title ?: responseSituation.suggestedScript} (${finalNotifyState.label})"
        } else {
          "Respuesta: ${clip?.title ?: responseSituation.suggestedScript} (${finalNotifyState.label})"
        }

        if (finalNotifyState == DeliveryState.ENVIADO_LAN || finalNotifyState == DeliveryState.RECIBIDO_DISPOSITIVO) {
          hostBridge.onEpisodeAutomationEvent(com.example.data.model.AutomationTrigger.AVISO_ENTREGADO, updated)
        }
        scheduleAutoMailboxTimeout(scope, episodeId)
      }
    }
  }

  private fun chooseSituationForResidentAndIntent(
    intent: VisitorIntent,
    resident: ResidentEntity?,
    inSchedule: Boolean,
    homeMode: HomeMode
  ): AudioSituation {
    if (homeMode == HomeMode.NOCTURNO) return AudioSituation.NOCTURNO
    if (!hostBridge.hasWifiConnectivity()) return AudioSituation.PERDIDA_WIFI
    if (intent == VisitorIntent.ENTREGA_PAQUETE) {
      return if (homeMode == HomeMode.AUSENTE || (resident != null && resident.availability == AvailabilityStatus.FUERA_DE_CASA)) {
        AudioSituation.INSTRUCCIONES_PAQUETE
      } else {
        AudioSituation.ENTREGA_PAQUETE
      }
    }
    if (intent == VisitorIntent.SOLICITAR_ESPERA) return AudioSituation.ESPERA_RESPUESTA
    if (resident != null) {
      if (!inSchedule || resident.availability == AvailabilityStatus.FUERA_DE_CASA || resident.availability == AvailabilityStatus.NO_MOLESTAR) {
        return AudioSituation.NO_DISPONIBLE
      }
      if (resident.availability == AvailabilityStatus.OCUPADO) {
        return AudioSituation.FAMILIAR_OCUPADO
      }
      return AudioSituation.FAMILIAR_NOTIFICADO
    }
    return when (intent) {
      VisitorIntent.NO_ENTENDIDO -> AudioSituation.ERROR_RECONOCIMIENTO
      else -> AudioSituation.PREGUNTAR_A_QUIEN_BUSCA
    }
  }

  private fun scheduleAutoMailboxTimeout(scope: CoroutineScope, episodeId: String) {
    waitingTimeoutJob?.cancel()
    waitingTimeoutJob = scope.launch {
      delay(45_000L)
      val cur = _currentEpisode.value
      if (cur != null && cur.episodeId == episodeId &&
        (cur.state == ReceptionEpisodeState.WAITING_FOR_RESIDENT || cur.state == ReceptionEpisodeState.NOTIFYING_RESIDENT)
      ) {
        val offerClip = playHumanSituation(AudioSituation.OFRECER_MENSAJE, episodeId)
        val next = cur.copy(
          state = ReceptionEpisodeState.MESSAGE_CAPTURE,
          playedSituation = AudioSituation.OFRECER_MENSAJE,
          playedClipTitle = offerClip?.title ?: missingLabel(AudioSituation.OFRECER_MENSAJE),
          needsAttention = true,
          updatedAtMillis = System.currentTimeMillis()
        )
        persistEpisode(next)
        _lastResponseConfirmation.value = "Sin respuesta del familiar → ${offerClip?.title ?: AudioSituation.OFRECER_MENSAJE.suggestedScript}"
        hostBridge.onEpisodeAutomationEvent(com.example.data.model.AutomationTrigger.PERSONA_NO_RESPONDE, next)
      }
    }
  }

  suspend fun requestVisitorAudioConsent(episodeId: String) {
    val cur = _currentEpisode.value?.takeIf { it.episodeId == episodeId } ?: return
    _awaitingAudioConsentEpisodeId.value = episodeId
    val clip = playHumanSituation(AudioSituation.AVISO_PRIVACIDAD_GRABACION, episodeId)
    persistEpisode(
      cur.copy(
        state = ReceptionEpisodeState.MESSAGE_CAPTURE,
        playedSituation = AudioSituation.AVISO_PRIVACIDAD_GRABACION,
        playedClipTitle = clip?.title ?: missingLabel(AudioSituation.AVISO_PRIVACIDAD_GRABACION),
        updatedAtMillis = System.currentTimeMillis()
      )
    )
    addTurn(episodeId, "LIBIAMA", clip?.title ?: AudioSituation.AVISO_PRIVACIDAD_GRABACION.suggestedScript, decisionReason = "Solicitado consentimiento explícito de grabación", situation = AudioSituation.AVISO_PRIVACIDAD_GRABACION)
  }

  suspend fun cancelAudioConsent(episodeId: String) {
    if (_awaitingAudioConsentEpisodeId.value == episodeId) _awaitingAudioConsentEpisodeId.value = null
    val cur = _currentEpisode.value?.takeIf { it.episodeId == episodeId } ?: return
    addTurn(episodeId, "SISTEMA", "El visitante prefirió no grabar audio; solo registro textual.", decisionReason = "Sin consentimiento de grabación")
    persistEpisode(cur.copy(updatedAtMillis = System.currentTimeMillis()))
  }

  suspend fun saveConsentAudioMessage(
    episodeId: String,
    audioPath: String,
    durationSec: Int,
    noteText: String
  ) {
    _awaitingAudioConsentEpisodeId.value = null
    val cur = _currentEpisode.value?.takeIf { it.episodeId == episodeId } ?: return
    repository.saveVisitorMessage(
      VisitorMessageEntity(
        episodeId = episodeId,
        visitorName = cur.visitorName,
        requestedResidentName = cur.requestedResidentName,
        intentName = cur.detectedIntent.label,
        deliveryType = cur.deliveryType,
        noteText = noteText.ifBlank { "Nota de voz grabada con autorización (${durationSec}s)" },
        audioFilePath = audioPath,
        durationSeconds = durationSec,
        recordingConsentGiven = true,
        fieldConfidenceNote = "Audio autorizado por visitante"
      )
    )
    val confirmClip = playHumanSituation(AudioSituation.MENSAJE_REGISTRADO, episodeId)
    val saved = cur.copy(
      state = ReceptionEpisodeState.MESSAGE_SAVED,
      playedSituation = AudioSituation.MENSAJE_REGISTRADO,
      playedClipTitle = confirmClip?.title ?: missingLabel(AudioSituation.MENSAJE_REGISTRADO),
      updatedAtMillis = System.currentTimeMillis()
    )
    persistEpisode(saved)
    lastEpisodeCompletedAtMs = System.currentTimeMillis()
    _lastResponseConfirmation.value = "Nota de voz autorizada guardada (${durationSec}s)"
    hostBridge.onEpisodeAutomationEvent(com.example.data.model.AutomationTrigger.MENSAJE_GUARDADO, saved)
  }

  suspend fun respondWithSituation(episodeId: String, situation: AudioSituation, newState: ReceptionEpisodeState? = null) {
    val cur = _currentEpisode.value?.takeIf { it.episodeId == episodeId } ?: repository.getEpisode(episodeId) ?: return
    val clip = playHumanSituation(situation, episodeId)
    val next = cur.copy(
      state = newState ?: cur.state,
      playedSituation = situation,
      playedClipTitle = clip?.title ?: missingLabel(situation),
      updatedAtMillis = System.currentTimeMillis()
    )
    persistEpisode(next)
    addTurn(episodeId, "LIBIAMA", clip?.title ?: situation.suggestedScript, decisionReason = "Respuesta rápida", situation = situation)
    _lastResponseConfirmation.value = "Respondido: ${clip?.title ?: situation.suggestedScript}"
  }

  suspend fun markEpisodeAttended(episodeId: String) {
    waitingTimeoutJob?.cancel()
    val cur = _currentEpisode.value?.takeIf { it.episodeId == episodeId } ?: repository.getEpisode(episodeId) ?: return
    val next = cur.copy(
      state = ReceptionEpisodeState.VISIT_COMPLETED,
      residentNotifyState = DeliveryState.ATENDIDO,
      needsAttention = false,
      updatedAtMillis = System.currentTimeMillis()
    )
    persistEpisode(next)
    lastEpisodeCompletedAtMs = System.currentTimeMillis()
    _lastResponseConfirmation.value = "Visita atendida y cerrada correctamente"
    hostBridge.onEpisodeAutomationEvent(com.example.data.model.AutomationTrigger.VISITA_FINALIZADA, next)
  }

  suspend fun cancelActiveEpisode(episodeId: String) {
    waitingTimeoutJob?.cancel()
    listenFollowUpJob?.cancel()
    asrEngine.stopListening()
    val cur = _currentEpisode.value?.takeIf { it.episodeId == episodeId } ?: repository.getEpisode(episodeId) ?: return
    persistEpisode(cur.copy(state = ReceptionEpisodeState.CANCELLED, needsAttention = false, updatedAtMillis = System.currentTimeMillis()))
    lastEpisodeCompletedAtMs = System.currentTimeMillis()
    _lastResponseConfirmation.value = "Episodio cerrado — escucha continua activa"
  }

  private suspend fun playHumanSituation(situation: AudioSituation, episodeId: String): AudioClipEntity? {
    val mode = prefs.getOnce().audioSelectionMode
    val clip = repository.resolveSpokenHumanAudio(situation, mode)
    if (clip != null) {
      _missingHumanSituation.value = null
      audioEngine.playClip(clip)
      return clip
    } else {
      // Strictly NO TTS and NO acoustic tone substitution for speech prompts
      _missingHumanSituation.value = situation
      repository.logEvent(
        EventCategory.VOZ,
        EventSeverity.ALERTA,
        "Falta audio humano para ${situation.label}",
        "Graba o importa tu voz en Audios. Frase sugerida: \"${situation.suggestedScript}\"",
        episodeId
      )
      return null
    }
  }

  private fun missingLabel(situation: AudioSituation): String = "Falta grabar audio humano (${situation.label})"

  private fun isWithinSchedule(resident: ResidentEntity): Boolean {
    val cal = Calendar.getInstance()
    val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    val startMin = resident.scheduleStartHour * 60 + resident.scheduleStartMinute
    val endMin = resident.scheduleEndHour * 60 + resident.scheduleEndMinute
    return if (startMin <= endMin) nowMin in startMin..endMin else (nowMin >= startMin || nowMin <= endMin)
  }

  private fun buildReasonSummary(parsed: ParsedVisitorUtterance, ep: VisitEpisodeEntity): String {
    val delivery = parsed.deliveryType ?: ep.deliveryType
    return when (parsed.intent) {
      VisitorIntent.ENTREGA_PAQUETE -> listOfNotNull("Entrega", delivery.takeIf { it.isNotBlank() }).joinToString(": ")
      VisitorIntent.DEJAR_MENSAJE -> "Deja recado"
      VisitorIntent.URGENCIA -> "Urgencia reportada"
      VisitorIntent.SOLICITAR_LLAMADA -> parsed.requestedResident?.let { "Solicita llamada con ${it.name}" } ?: "Solicita llamada interna"
      VisitorIntent.SOLICITAR_PERSONA -> parsed.requestedResident?.let { "Busca a ${it.name}" } ?: "Busca a un familiar"
      else -> parsed.intent.label
    }
  }

  private suspend fun persistEpisode(episode: VisitEpisodeEntity) {
    _currentEpisode.value = episode
    repository.upsertEpisode(episode)
  }

  private suspend fun addTurn(
    episodeId: String,
    speakerRole: String,
    rawTranscript: String,
    detectedIntent: String = "",
    resolvedEntity: String = "",
    decisionReason: String = "",
    situation: AudioSituation? = null
  ) {
    repository.addConversationTurn(
      ConversationTurnEntity(
        episodeId = episodeId,
        speakerRole = speakerRole,
        rawTranscript = rawTranscript,
        detectedIntent = detectedIntent,
        resolvedEntity = resolvedEntity,
        decisionReason = decisionReason,
        audioSituationName = situation?.label ?: ""
      )
    )
  }

  private fun isEpisodeActive(state: ReceptionEpisodeState): Boolean =
    state != ReceptionEpisodeState.IDLE &&
      state != ReceptionEpisodeState.VISIT_COMPLETED &&
      state != ReceptionEpisodeState.CANCELLED

  private fun newEpisodeId(): String = "ep_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}"
}
