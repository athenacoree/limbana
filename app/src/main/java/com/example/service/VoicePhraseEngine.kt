package com.example.service

import com.example.data.db.PhraseTriggerEntity
import com.example.data.db.ResidentEntity
import com.example.data.model.AudioSituation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

data class PhraseMatchResult(
  val rawTranscript: String,
  val detectedIntent: String,
  val suggestedSituation: AudioSituation,
  val matchedPhrase: PhraseTriggerEntity? = null,
  val matchedResident: ResidentEntity? = null,
  val parsed: ParsedVisitorUtterance? = null
)

/**
 * Unified voice-to-intent facade delegating Android-first ASR to EmbeddedVoskAsrEngine
 * (with optional Vosk fallback) and NLU to IntentEntityParser. Used by diagnostics and reception.
 */
class VoicePhraseEngine(
  val asrEngine: EmbeddedVoskAsrEngine
) {
  val isListening: StateFlow<Boolean> = asrEngine.isListening
  val lastTranscript: StateFlow<String> = asrEngine.partialTranscript
  val statusNote: StateFlow<String> = asrEngine.statusNote
  val engineMode: StateFlow<AsrEngineMode> = asrEngine.engineMode

  fun hasPermission(): Boolean = asrEngine.hasMicPermission()

  fun startSingleCapture(
    scope: CoroutineScope,
    timeoutSeconds: Int = 45,
    preferLightweight: Boolean = false,
    onResult: (AsrCaptureResult) -> Unit
  ) {
    asrEngine.startListeningWindow(
      scope = scope,
      timeoutSeconds = timeoutSeconds,
      preferLightweight = preferLightweight,
      onCompleted = onResult
    )
  }

  fun stop() = asrEngine.stopListening()

  fun matchTranscript(
    transcript: String,
    phrases: List<PhraseTriggerEntity>,
    residents: List<ResidentEntity>
  ): PhraseMatchResult {
    val parsed = IntentEntityParser.parse(transcript, phrases, residents)
    return PhraseMatchResult(
      rawTranscript = transcript,
      detectedIntent = parsed.intent.name,
      suggestedSituation = parsed.suggestedSituation,
      matchedPhrase = parsed.matchedPhraseTrigger,
      matchedResident = parsed.requestedResident,
      parsed = parsed
    )
  }
}
