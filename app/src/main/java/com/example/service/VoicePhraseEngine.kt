package com.example.service

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.example.data.db.PhraseTriggerEntity
import com.example.data.db.ResidentEntity
import com.example.data.model.AudioSituation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.Normalizer

data class PhraseMatchResult(
  val rawTranscript: String,
  val detectedIntent: String,
  val suggestedSituation: AudioSituation,
  val matchedPhrase: PhraseTriggerEntity? = null,
  val matchedResident: ResidentEntity? = null
)

class VoicePhraseEngine(private val context: Context) {
  private val _isListening = MutableStateFlow(false)
  val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

  private val _lastTranscript = MutableStateFlow("")
  val lastTranscript: StateFlow<String> = _lastTranscript.asStateFlow()

  private val _statusNote = MutableStateFlow("Reconocimiento de palabras en espera")
  val statusNote: StateFlow<String> = _statusNote.asStateFlow()

  private var recognizer: SpeechRecognizer? = null

  fun isAvailableOnDevice(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

  fun hasPermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

  fun startSingleCapture(onResult: (String) -> Unit) {
    if (!hasPermission()) {
      _statusNote.value = "Permiso de micrófono requerido para reconocer voz."
      return
    }
    if (!isAvailableOnDevice()) {
      _statusNote.value = "Motor de reconocimiento de voz del sistema no disponible en este teléfono."
      return
    }

    stop()
    val sr = SpeechRecognizer.createSpeechRecognizer(context)
    recognizer = sr
    sr.setRecognitionListener(object : RecognitionListener {
      override fun onReadyForSpeech(params: Bundle?) {
        _isListening.value = true
        _statusNote.value = "Escuchando palabras o nombre..."
      }
      override fun onBeginningOfSpeech() {}
      override fun onRmsChanged(rmsdB: Float) {}
      override fun onBufferReceived(buffer: ByteArray?) {}
      override fun onEndOfSpeech() {
        _isListening.value = false
      }
      override fun onError(error: Int) {
        _isListening.value = false
        _statusNote.value = when (error) {
          SpeechRecognizer.ERROR_NO_MATCH -> "No se entendió una frase clara."
          SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Sin voz detectada a tiempo."
          SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "El motor del sistema requiere paquete offline de español."
          else -> "Reconocimiento detenido (código $error)."
        }
      }
      override fun onResults(results: Bundle?) {
        _isListening.value = false
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val best = matches?.firstOrNull().orEmpty()
        if (best.isNotBlank()) {
          _lastTranscript.value = best
          _statusNote.value = "Palabras reconocidas: \"$best\""
          onResult(best)
        }
      }
      override fun onPartialResults(partialResults: Bundle?) {
        val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
        if (!partial.isNullOrBlank()) _lastTranscript.value = partial
      }
      override fun onEvent(eventType: Int, params: Bundle?) {}
    })

    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
      putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
      putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
      putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
      putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
      putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
    }
    sr.startListening(intent)
  }

  fun stop() {
    _isListening.value = false
    runCatching {
      recognizer?.stopListening()
      recognizer?.destroy()
    }
    recognizer = null
  }

  fun matchTranscript(
    transcript: String,
    phrases: List<PhraseTriggerEntity>,
    residents: List<ResidentEntity>
  ): PhraseMatchResult {
    val normInput = normalize(transcript)
    if (normInput.isBlank()) {
      return PhraseMatchResult(transcript, "SIN_TEXTO", AudioSituation.BIENVENIDA_VISITA)
    }

    val phraseHit = phrases.firstOrNull { trigger ->
      trigger.isEnabled && normInput.contains(normalize(trigger.phrase))
    }

    val residentHit = residents.firstOrNull { res ->
      val names = buildList {
        add(normalize(res.name))
        res.name.split(" ").firstOrNull()?.let { add(normalize(it)) }
        res.voiceAliases.split(",").map { normalize(it) }.filter { it.isNotBlank() }.forEach { add(it) }
      }
      names.any { alias -> alias.length >= 3 && normInput.contains(alias) }
    } ?: phraseHit?.targetResidentId?.let { id -> residents.firstOrNull { it.id == id } }

    // Recognize multiple natural ways to express the same visitor intent
    val (intent, situation) = when {
      phraseHit != null -> phraseHit.intentGroup to phraseHit.situation
      listOf("paquete", "entrega", "mensajeria", "correo", "envio", "repartidor").any { normInput.contains(it) } ->
        "ENTREGA_PAQUETERIA" to AudioSituation.ENTREGA_PAQUETE
      listOf("emergencia", "urgente", "ayuda", "auxilio").any { normInput.contains(it) } ->
        "URGENCIA" to AudioSituation.EMERGENCIA
      listOf("busco a", "se encuentra", "esta ", "hablar con", "llamar a", "ver a", "vengo por", "preguntando por").any { normInput.contains(it) } || residentHit != null ->
        "SOLICITUD_PERSONA" to AudioSituation.ESPERA_RESPUESTA
      listOf("adios", "hasta luego", "me retiro", "ya me voy", "gracias").any { normInput.contains(it) } ->
        "DESPEDIDA" to AudioSituation.DESPEDIDA
      else -> "SALUDO_GENERAL" to AudioSituation.BIENVENIDA_VISITA
    }

    return PhraseMatchResult(
      rawTranscript = transcript,
      detectedIntent = intent,
      suggestedSituation = situation,
      matchedPhrase = phraseHit,
      matchedResident = residentHit
    )
  }

  private fun normalize(text: String): String {
    val decomposed = Normalizer.normalize(text.lowercase().trim(), Normalizer.Form.NFD)
    return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
  }
}
