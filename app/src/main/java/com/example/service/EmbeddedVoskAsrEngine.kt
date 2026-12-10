package com.example.service

import android.Manifest
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipInputStream

enum class AsrEngineMode(val label: String) {
  IDLE("En espera"),
  VOSK_OFFLINE("Vosk español embebido (offline)"),
  ANDROID_ON_DEVICE("Motor local Android 12+"),
  ANDROID_SYSTEM_OFFLINE("Servicio de voz Android (conexión según proveedor)"),
  LIGHTWEIGHT_FALLBACK("Escucha acústica activa (VAD)")
}

data class AsrCaptureResult(
  val transcript: String,
  val asrConfidence: Float,
  val modeUsed: AsrEngineMode,
  val statusReason: String,
  val voiceDetectedInWindow: Boolean = false
)

/**
 * Android-first ASR engine for the Galaxy J4 and companion phones.
 * Priority:
 * 1) Android on-device SpeechRecognizer when API 31+ and Spanish offline support are available.
 * 2) The installed Android SpeechRecognizer service (offline capability is never assumed).
 * 3) Embedded Vosk on demand only when Android recognition is unavailable and RAM is sufficient.
 * 4) Acoustic VAD fallback with an honest status when no text engine can run.
 *
 * Each turn ends after the recognizer detects a natural pause. The duration is a safety ceiling,
 * not a ten-second countdown; ReceptionStateMachine starts the next turn when the dialogue needs it.
 */
class EmbeddedVoskAsrEngine(
  private val context: Context,
  private val captureCoordinator: AudioCaptureCoordinator
) {
  private val _engineMode = MutableStateFlow(AsrEngineMode.IDLE)
  val engineMode: StateFlow<AsrEngineMode> = _engineMode.asStateFlow()

  private val _isListening = MutableStateFlow(false)
  val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

  private val _isModelLoadedInRam = MutableStateFlow(false)
  val isModelLoadedInRam: StateFlow<Boolean> = _isModelLoadedInRam.asStateFlow()

  private val _partialTranscript = MutableStateFlow("")
  val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

  private val _listenTotalSeconds = MutableStateFlow(45)
  val listenTotalSeconds: StateFlow<Int> = _listenTotalSeconds.asStateFlow()

  private val _listenRemainingSeconds = MutableStateFlow(0)
  val listenRemainingSeconds: StateFlow<Int> = _listenRemainingSeconds.asStateFlow()

  private val _voiceEnergyDetectedInWindow = MutableStateFlow(false)
  val voiceEnergyDetectedInWindow: StateFlow<Boolean> = _voiceEnergyDetectedInWindow.asStateFlow()

  private val _lastCompletedResult = MutableStateFlow<AsrCaptureResult?>(null)
  val lastCompletedResult: StateFlow<AsrCaptureResult?> = _lastCompletedResult.asStateFlow()

  private val _statusNote = MutableStateFlow("Listo: escucha automática esperando voz o toque")
  val statusNote: StateFlow<String> = _statusNote.asStateFlow()

  private val modelLock = Any()
  @Volatile private var activeModel: Model? = null
  @Volatile private var activeRecognizer: Recognizer? = null
  private var systemSpeechRecognizer: SpeechRecognizer? = null
  private var listenJob: Job? = null
  private val abortRequested = AtomicBoolean(false)

  fun hasMicPermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

  fun refreshModelAvailability(): Pair<Boolean, String> = DeviceCapabilityProfiler.canLoadVoskSafely(context)

  fun startListeningWindow(
    scope: CoroutineScope,
    timeoutSeconds: Int = 45,
    preferLightweight: Boolean = false,
    onPartial: (String) -> Unit = {},
    onCompleted: (AsrCaptureResult) -> Unit
  ) {
    stopListening()
    abortRequested.set(false)
    val boundedTimeout = timeoutSeconds.coerceIn(15, 90)
    _listenTotalSeconds.value = boundedTimeout
    _listenRemainingSeconds.value = boundedTimeout
    _voiceEnergyDetectedInWindow.value = false
    _partialTranscript.value = ""

    if (!hasMicPermission()) {
      _engineMode.value = AsrEngineMode.LIGHTWEIGHT_FALLBACK
      _listenRemainingSeconds.value = 0
      val msg = "Permiso de micrófono requerido para escuchar tu voz."
      _statusNote.value = msg
      val res = AsrCaptureResult(
        transcript = "",
        asrConfidence = 0f,
        modeUsed = AsrEngineMode.LIGHTWEIGHT_FALLBACK,
        statusReason = msg,
        voiceDetectedInWindow = false
      )
      _lastCompletedResult.value = res
      onCompleted(res)
      return
    }

    captureCoordinator.setTriggerSuppression(true)
    val (voskOk, _) = DeviceCapabilityProfiler.canLoadVoskSafely(context)
    val caps = DeviceCapabilityProfiler.inspect(context)

    // Android is the normal first choice. On API 31+ prefer its on-device service only
    // when the platform reports that it exists; this still does not prove that Spanish
    // is installed, so errors fall back cleanly below.
    if (!preferLightweight && caps.hasAndroid12OnDeviceSpeech && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      runSystemSpeechWindow(
        scope = scope,
        useOnDeviceApi = true,
        timeoutSeconds = boundedTimeout,
        onPartial = onPartial,
        onCompleted = { res ->
          _lastCompletedResult.value = res
          onCompleted(res)
        }
      )
      return
    }

    // Use the ordinary Android recognizer before loading any native Vosk model.
    if (!preferLightweight && caps.hasSystemSpeechService) {
      runSystemSpeechWindow(
        scope = scope,
        useOnDeviceApi = false,
        timeoutSeconds = boundedTimeout,
        onPartial = onPartial,
        onCompleted = { res ->
          _lastCompletedResult.value = res
          onCompleted(res)
        }
      )
      return
    }

    // Vosk is an optional on-demand fallback, guarded by available RAM.
    if (!preferLightweight && voskOk) {
      runVoskWindow(scope, boundedTimeout, onPartial) { res ->
        _lastCompletedResult.value = res
        onCompleted(res)
      }
      return
    }

    // Active acoustic VAD timed wait window (never exits silently in 0ms)
    runAcousticVadWaitWindow(scope, boundedTimeout) { res ->
      _lastCompletedResult.value = res
      onCompleted(res)
    }
  }

  private fun runVoskWindow(
    scope: CoroutineScope,
    timeoutSeconds: Int,
    onPartial: (String) -> Unit,
    onCompleted: (AsrCaptureResult) -> Unit
  ) {
    _engineMode.value = AsrEngineMode.VOSK_OFFLINE
    _isListening.value = true
    _partialTranscript.value = ""
    _statusNote.value = "Cargando modelo español Vosk bajo demanda..."

    listenJob = scope.launch(Dispatchers.IO) {
      var finalTranscript = ""
      var confidence = 0f
      var statusMsg = "Captura finalizada"
      var heardAnySpeech = false

      try {
        val modelDir = DeviceCapabilityProfiler.getVoskModelDir(context)
        val model = synchronized(modelLock) {
          activeModel ?: Model(modelDir.absolutePath).also {
            activeModel = it
            _isModelLoadedInRam.value = true
          }
        }
        val recognizer = Recognizer(model, 16000.0f).apply {
          setWords(true)
        }
        synchronized(modelLock) { activeRecognizer = recognizer }

        val wasMonitoring = captureCoordinator.ownerState.value == MicOwnerState.WATCHING_KNOCK_VAD
        if (!wasMonitoring) captureCoordinator.startMonitoring(scope)

        var lastSpeechActivity = System.currentTimeMillis()
        val startMs = System.currentTimeMillis()
        val hardDeadline = startMs + (timeoutSeconds * 1000L)

        captureCoordinator.attachAsrSink { samples, count ->
          if (abortRequested.get()) return@attachAsrSink
          if (captureCoordinator.isVadActive.value) {
            heardAnySpeech = true
            _voiceEnergyDetectedInWindow.value = true
          }
          val accepted = runCatching { recognizer.acceptWaveForm(samples, count) }.getOrDefault(false)
          if (accepted) {
            val resJson = runCatching { JSONObject(recognizer.result) }.getOrNull()
            val text = resJson?.optString("text", "")?.trim().orEmpty()
            if (text.isNotBlank()) {
              heardAnySpeech = true
              _voiceEnergyDetectedInWindow.value = true
              lastSpeechActivity = System.currentTimeMillis()
              finalTranscript = if (finalTranscript.isBlank()) text else "$finalTranscript $text"
              _partialTranscript.value = finalTranscript
              confidence = extractAverageWordConf(resJson)
              onPartial(finalTranscript)
            }
          } else {
            val partJson = runCatching { JSONObject(recognizer.partialResult) }.getOrNull()
            val partial = partJson?.optString("partial", "")?.trim().orEmpty()
            if (partial.isNotBlank()) {
              heardAnySpeech = true
              _voiceEnergyDetectedInWindow.value = true
              lastSpeechActivity = System.currentTimeMillis()
              val display = if (finalTranscript.isBlank()) partial else "$finalTranscript $partial"
              _partialTranscript.value = display
              onPartial(display)
            }
          }
        }

        while (isActive && !abortRequested.get()) {
          val now = System.currentTimeMillis()
          val remainingMs = hardDeadline - now
          if (remainingMs <= 0L) break
          val remSec = ((remainingMs + 999L) / 1000L).toInt().coerceIn(0, timeoutSeconds)
          _listenRemainingSeconds.value = remSec
          _statusNote.value = if (_voiceEnergyDetectedInWindow.value) {
            "Voz detectada • escuchando (${remSec}s)"
          } else {
            "Esperando voz (límite de seguridad ${remSec}s)"
          }
          val silenceMs = now - lastSpeechActivity
          if (finalTranscript.isNotBlank() && silenceMs >= 2600L) break
          delay(160L)
        }

        captureCoordinator.attachAsrSink(null)
        val tailJson = runCatching { JSONObject(recognizer.finalResult) }.getOrNull()
        val tailText = tailJson?.optString("text", "")?.trim().orEmpty()
        if (tailText.isNotBlank()) {
          heardAnySpeech = true
          _voiceEnergyDetectedInWindow.value = true
          finalTranscript = if (finalTranscript.isBlank()) tailText else "$finalTranscript $tailText"
          val tailConf = extractAverageWordConf(tailJson)
          if (tailConf > 0f) confidence = if (confidence == 0f) tailConf else (confidence + tailConf) / 2f
        }

        if (finalTranscript.isNotBlank() && confidence == 0f) {
          confidence = 0.72f
        }
        statusMsg = if (finalTranscript.isNotBlank()) {
          "Escuchado: \"$finalTranscript\""
        } else if (heardAnySpeech) {
          "Voz captada en la ventana de ${timeoutSeconds}s sin palabras claras."
        } else {
          "Sin voz audible durante la espera de ${timeoutSeconds}s."
        }
      } catch (oom: OutOfMemoryError) {
        statusMsg = "Memoria justa para Vosk (${oom.localizedMessage ?: "OOM"}); cambiando a respaldo."
        _engineMode.value = AsrEngineMode.LIGHTWEIGHT_FALLBACK
      } catch (e: Exception) {
        statusMsg = "Error Vosk offline: ${e.localizedMessage ?: "desconocido"}"
      } finally {
        captureCoordinator.attachAsrSink(null)
        releaseVoskNativeMemory()
        _listenRemainingSeconds.value = 0
        _isListening.value = false
        captureCoordinator.setTriggerSuppression(false)
        _statusNote.value = "$statusMsg • Vigilancia activa"
      }

      if (!abortRequested.get()) {
        withContext(Dispatchers.Main) {
          onCompleted(
            AsrCaptureResult(
              transcript = finalTranscript.trim(),
              asrConfidence = confidence.coerceIn(0f, 1f),
              modeUsed = if (_engineMode.value == AsrEngineMode.LIGHTWEIGHT_FALLBACK) {
                AsrEngineMode.LIGHTWEIGHT_FALLBACK
              } else {
                AsrEngineMode.VOSK_OFFLINE
              },
              statusReason = statusMsg,
              voiceDetectedInWindow = heardAnySpeech || finalTranscript.isNotBlank()
            )
          )
        }
      }
    }
  }

  private fun runSystemSpeechWindow(
    scope: CoroutineScope,
    useOnDeviceApi: Boolean,
    timeoutSeconds: Int,
    onPartial: (String) -> Unit,
    onCompleted: (AsrCaptureResult) -> Unit
  ) {
    val activeMode = if (useOnDeviceApi && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      AsrEngineMode.ANDROID_ON_DEVICE
    } else {
      AsrEngineMode.ANDROID_SYSTEM_OFFLINE
    }
    _engineMode.value = activeMode
    _isListening.value = true
    _partialTranscript.value = ""
    _listenRemainingSeconds.value = timeoutSeconds
    _statusNote.value = "Escuchando conversación... el turno termina tras una pausa natural (máximo de seguridad ${timeoutSeconds}s)"

    // Release AudioRecord cleanly so Android SpeechRecognizer gets exclusive microphone access
    captureCoordinator.pauseForExternalSpeechRecognizer()

    listenJob = scope.launch(Dispatchers.Main) {
      val startedAtMs = System.currentTimeMillis()
      val hardDeadline = startedAtMs + (timeoutSeconds * 1000L)
      var finished = false
      var earlyFallbackToVad = false
      var remainingFallbackSeconds = 4

      fun cleanupRecognizer() {
        runCatching { systemSpeechRecognizer?.destroy() }
        systemSpeechRecognizer = null
      }

      fun completeNow(txt: String, conf: Float, msg: String, voiceDetected: Boolean) {
        if (finished || abortRequested.get()) return
        finished = true
        cleanupRecognizer()
        _listenRemainingSeconds.value = 0
        _isListening.value = false
        _statusNote.value = msg
        captureCoordinator.resumeAfterExternalSpeechRecognizer(scope)
        captureCoordinator.setTriggerSuppression(false)
        onCompleted(
          AsrCaptureResult(
            transcript = txt,
            asrConfidence = conf,
            modeUsed = activeMode,
            statusReason = msg,
            voiceDetectedInWindow = voiceDetected || txt.isNotBlank()
          )
        )
      }

      // Give AudioRecord's IO loop time to exit and release the physical mic.
      delay(150L)

      val sr = runCatching {
        if (useOnDeviceApi && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
          SpeechRecognizer.createSpeechRecognizer(context)
        }
      }.getOrNull()

      if (sr == null) {
        captureCoordinator.resumeAfterExternalSpeechRecognizer(scope)
        runAcousticVadWaitWindow(scope, timeoutSeconds, onCompleted)
        return@launch
      }

      systemSpeechRecognizer = sr
      sr.setRecognitionListener(object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
          _statusNote.value = "Micrófono listo • puedes hablar"
        }
        override fun onBeginningOfSpeech() {
          _voiceEnergyDetectedInWindow.value = true
          _statusNote.value = "Voz detectada • continúa hablando"
        }
        override fun onRmsChanged(rmsdB: Float) {
          if (rmsdB > 4.5f) {
            _voiceEnergyDetectedInWindow.value = true
          }
        }
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {
          _statusNote.value = "Procesando lo que dijiste..."
        }
        override fun onError(error: Int) {
          val partial = _partialTranscript.value.trim()
          if (partial.isNotBlank()) {
            completeNow(partial, 0.65f, "Escuchado: \"$partial\"", true)
            return
          }
          val elapsedMs = System.currentTimeMillis() - startedAtMs
          val remSec = (((hardDeadline - System.currentTimeMillis()) + 999L) / 1000L).toInt()
          // If SpeechRecognizer failed immediately (e.g., offline language pack not present),
          // continue cleanly in acoustic VAD wait window instead of failing silently in 0ms!
          val retryableServiceError = error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT &&
            error != SpeechRecognizer.ERROR_NO_MATCH &&
            error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
          if (!finished && !abortRequested.get() && retryableServiceError &&
            elapsedMs < (timeoutSeconds * 1000L - 2500L) && remSec >= 2
          ) {
            finished = true
            earlyFallbackToVad = true
            remainingFallbackSeconds = remSec.coerceIn(3, timeoutSeconds)
            cleanupRecognizer()
          } else {
            val errMsg = when (error) {
              SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_NO_MATCH ->
                if (_voiceEnergyDetectedInWindow.value) "Se detectó voz sin palabras claras (${timeoutSeconds}s)."
                else "Tiempo de espera completado (${timeoutSeconds}s) sin voz clara."
              else -> "Motor Android sin texto (código $error); espera completada."
            }
            completeNow("", 0f, errMsg, _voiceEnergyDetectedInWindow.value)
          }
        }
        override fun onResults(results: Bundle?) {
          val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
          val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
          val text = matches?.firstOrNull()?.trim().orEmpty()
          val conf = scores?.firstOrNull()?.takeIf { it in 0f..1f } ?: if (text.isNotBlank()) 0.78f else 0f
          val finalMsg = if (text.isNotBlank()) {
            "Escuchado: \"$text\""
          } else {
            "No se reconocieron palabras claras durante ${timeoutSeconds}s."
          }
          completeNow(text, conf, finalMsg, text.isNotBlank() || _voiceEnergyDetectedInWindow.value)
        }
        override fun onPartialResults(partialResults: Bundle?) {
          val p = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
          if (p.isNotBlank()) {
            _voiceEnergyDetectedInWindow.value = true
            _partialTranscript.value = p
            onPartial(p)
          }
        }
        override fun onEvent(eventType: Int, params: Bundle?) {}
      })

      val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "es")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2600L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1200L)
      }
      runCatching { sr.startListening(intent) }.onFailure {
        finished = true
        earlyFallbackToVad = true
        remainingFallbackSeconds = timeoutSeconds
        cleanupRecognizer()
      }

      while (!finished && isActive && !abortRequested.get() && System.currentTimeMillis() < hardDeadline) {
        val remSec = (((hardDeadline - System.currentTimeMillis()) + 999L) / 1000L).toInt().coerceIn(0, timeoutSeconds)
        _listenRemainingSeconds.value = remSec
        if (_partialTranscript.value.isNotBlank()) {
          _statusNote.value = "Captando \"${_partialTranscript.value}\" (${remSec}s)"
        } else if (_voiceEnergyDetectedInWindow.value) {
          _statusNote.value = "Voz detectada • continúa hablando (límite de seguridad ${remSec}s)"
        } else {
          _statusNote.value = "Esperando voz • puedes hablar"
        }
        delay(250L)
      }

      if (earlyFallbackToVad && !abortRequested.get()) {
        captureCoordinator.resumeAfterExternalSpeechRecognizer(scope)
        val (voskAvailable, _) = DeviceCapabilityProfiler.canLoadVoskSafely(context)
        if (voskAvailable) {
          runVoskWindow(scope, remainingFallbackSeconds, onPartial, onCompleted)
        } else {
          runAcousticVadWaitWindow(scope, remainingFallbackSeconds, onCompleted)
        }
        return@launch
      }

      if (!finished && !abortRequested.get()) {
        runCatching { sr.stopListening() }
        delay(450L)
        val p = _partialTranscript.value.trim()
        completeNow(
          p,
          if (p.isNotBlank()) 0.62f else 0f,
          if (p.isNotBlank()) "Escuchado: \"$p\"" else "Tiempo de espera agotado (${timeoutSeconds}s).",
          p.isNotBlank() || _voiceEnergyDetectedInWindow.value
        )
      }
    }
  }

  private fun runAcousticVadWaitWindow(
    scope: CoroutineScope,
    timeoutSeconds: Int,
    onCompleted: (AsrCaptureResult) -> Unit
  ) {
    _engineMode.value = AsrEngineMode.LIGHTWEIGHT_FALLBACK
    _isListening.value = true
    val safeSec = timeoutSeconds.coerceIn(15, 90)
    _listenRemainingSeconds.value = safeSec
    _statusNote.value = "Esperando voz; el turno termina al detectar silencio o alcanzar el límite de seguridad."

    if (captureCoordinator.ownerState.value == MicOwnerState.IDLE ||
      captureCoordinator.ownerState.value == MicOwnerState.ERROR
    ) {
      captureCoordinator.startMonitoring(scope)
    }

    listenJob = scope.launch(Dispatchers.Main) {
      val startedAt = System.currentTimeMillis()
      val deadline = startedAt + (safeSec * 1000L)
      var heardVoice = _voiceEnergyDetectedInWindow.value
      var lastVoiceMs = if (heardVoice) startedAt else 0L

      while (isActive && !abortRequested.get()) {
        val now = System.currentTimeMillis()
        val remainingMs = deadline - now
        if (remainingMs <= 0L) break

        if (captureCoordinator.isVadActive.value) {
          heardVoice = true
          _voiceEnergyDetectedInWindow.value = true
          lastVoiceMs = now
        }

        val remSec = ((remainingMs + 999L) / 1000L).toInt().coerceIn(0, safeSec)
        _listenRemainingSeconds.value = remSec
        _statusNote.value = if (heardVoice) {
          "Voz detectada • continúa hablando"
        } else {
          "Escuchando ahora... habla (${remSec}s)"
        }

        // Complete after a natural quiet pause; keep listening up to the safety ceiling if nobody speaks.
        if (heardVoice && (now - startedAt) >= 3000L && (now - lastVoiceMs) >= 2600L && !captureCoordinator.isVadActive.value) {
          break
        }
        delay(180L)
      }

      _listenRemainingSeconds.value = 0
      _isListening.value = false
      captureCoordinator.setTriggerSuppression(false)

      if (!abortRequested.get()) {
        val reason = if (heardVoice) {
          "Se detectó voz, pero no hay motor de texto disponible. La visita queda pendiente de atención."
        } else {
          "Terminó el tiempo máximo de espera sin voz clara. La visita queda pendiente de atención."
        }
        _statusNote.value = reason
        onCompleted(
          AsrCaptureResult(
            transcript = "",
            asrConfidence = 0f,
            modeUsed = AsrEngineMode.LIGHTWEIGHT_FALLBACK,
            statusReason = reason,
            voiceDetectedInWindow = heardVoice
          )
        )
      }
    }
  }

  /**
   * Imports a local Vosk Spanish ZIP (e.g. vosk-model-small-es-0.42.zip) via SAF OpenDocument,
   * validating Zip-Slip safety and verifying conf/am/graph directory layout before activating.
   */
  suspend fun importModelZipFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
      releaseVoskNativeMemory()
      val targetDir = DeviceCapabilityProfiler.getVoskModelDir(context)
      val stagingDir = File(context.filesDir, "vosk_staging_${System.currentTimeMillis()}")
      stagingDir.mkdirs()

      context.contentResolver.openInputStream(uri)?.use { rawIn ->
        ZipInputStream(BufferedInputStream(rawIn)).use { zis ->
          var entry = zis.nextEntry
          val buffer = ByteArray(8192)
          while (entry != null) {
            val outFile = File(stagingDir, entry.name)
            // Zip-Slip guard
            if (!outFile.canonicalPath.startsWith(stagingDir.canonicalPath + File.separator)) {
              throw SecurityException("Entrada ZIP insegura: ${entry.name}")
            }
            if (entry.isDirectory) {
              outFile.mkdirs()
            } else {
              outFile.parentFile?.mkdirs()
              FileOutputStream(outFile).use { fos ->
                var len: Int
                while (zis.read(buffer).also { len = it } != -1) {
                  fos.write(buffer, 0, len)
                }
              }
            }
            zis.closeEntry()
            entry = zis.nextEntry
          }
        }
      } ?: error("No se pudo abrir el archivo ZIP seleccionado.")

      // Locate root directory containing conf, am, graph (handles zipped wrapper folder)
      val modelRoot = findVoskRootDir(stagingDir)
        ?: run {
          stagingDir.deleteRecursively()
          error("El ZIP no contiene un modelo Vosk válido (faltan carpetas conf, am o graph).")
        }

      if (targetDir.exists()) targetDir.deleteRecursively()
      val moved = modelRoot.renameTo(targetDir)
      if (!moved) {
        modelRoot.copyRecursively(targetDir, overwrite = true)
      }
      stagingDir.deleteRecursively()

      if (!DeviceCapabilityProfiler.isVoskModelValidOnDisk(context)) {
        error("El modelo extraído está incompleto.")
      }
      _statusNote.value = "Modelo español Vosk instalado en almacenamiento local."
      "Modelo Vosk español importado y verificado correctamente."
    }
  }

  private fun findVoskRootDir(dir: File): File? {
    if (File(dir, "conf").isDirectory && File(dir, "am").isDirectory && File(dir, "graph").isDirectory) {
      return dir
    }
    dir.listFiles()?.forEach { child ->
      if (child.isDirectory) {
        val found = findVoskRootDir(child)
        if (found != null) return found
      }
    }
    return null
  }

  private fun extractAverageWordConf(json: JSONObject?): Float {
    val arr = json?.optJSONArray("result") ?: return 0f
    if (arr.length() == 0) return 0f
    var sum = 0.0
    var count = 0
    for (i in 0 until arr.length()) {
      val obj = arr.optJSONObject(i) ?: continue
      if (obj.has("conf")) {
        sum += obj.optDouble("conf", 0.0)
        count++
      }
    }
    return if (count > 0) (sum / count).toFloat().coerceIn(0f, 1f) else 0f
  }

  fun stopListening() {
    abortRequested.set(true)
    listenJob?.cancel()
    listenJob = null
    captureCoordinator.attachAsrSink(null)
    runCatching {
      systemSpeechRecognizer?.stopListening()
      systemSpeechRecognizer?.destroy()
    }
    systemSpeechRecognizer = null
    releaseVoskNativeMemory()
    captureCoordinator.resumeAfterExternalSpeechRecognizer()
    captureCoordinator.setTriggerSuppression(false)
    _listenRemainingSeconds.value = 0
    _isListening.value = false
  }

  fun releaseVoskNativeMemory() {
    synchronized(modelLock) {
      runCatching { activeRecognizer?.close() }
      activeRecognizer = null
      runCatching { activeModel?.close() }
      activeModel = null
      _isModelLoadedInRam.value = false
    }
  }

  fun onTrimMemory(level: Int) {
    if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW || level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
      releaseVoskNativeMemory()
      _statusNote.value = "Memoria liberada automáticamente tras aviso del sistema."
    }
  }
}
