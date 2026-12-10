package com.example.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MicOwnerState(val label: String) {
  IDLE("En reposo"),
  WATCHING_KNOCK_VAD("Vigilando golpes y actividad vocal"),
  ASR_LISTENING_WINDOW("Escuchando petición del visitante"),
  SAMPLE_CAPTURE("Capturando muestra acústica"),
  PAUSED_FOR_CALL("Pausado por llamada activa"),
  PAUSED_AUDIO_FOCUS("Pausado por audio del sistema"),
  ERROR("Error o permiso faltante")
}

/**
 * Single owner of AudioRecord and AudioFocus across LIBIAMA.
 * Prevents knock detector, ASR, and MFCC profiler from competing for the microphone,
 * yields immediately to Telecom/carrier calls, and handles AudioFocus interruptions gracefully.
 */
class AudioCaptureCoordinator(
  private val context: Context,
  private val knockMonitor: AudioKnockMonitor
) {
  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

  private val _ownerState = MutableStateFlow(MicOwnerState.IDLE)
  val ownerState: StateFlow<MicOwnerState> = _ownerState.asStateFlow()

  private val _lastError = MutableStateFlow<String?>(null)
  val lastError: StateFlow<String?> = _lastError.asStateFlow()

  val isVadActive: StateFlow<Boolean> = knockMonitor.vadActive
  val liveLevel: StateFlow<Float> = knockMonitor.currentLevel

  private var captureJob: Job? = null
  @Volatile private var activeRecorder: AudioRecord? = null
  private var asrListener: ((ShortArray, Int) -> Unit)? = null
  private var sampleBuffer: MutableList<Short>? = null
  private var sampleTargetCount: Int = 0
  private var pausedByCall = false
  private var pausedByExternalAsr = false
  private var wasMonitoringBeforePause = false
  private var wasMonitoringBeforeExternalAsr = false
  private var activeScope: CoroutineScope? = null

  private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
    when (change) {
      AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
        if (_ownerState.value != MicOwnerState.PAUSED_FOR_CALL &&
          _ownerState.value != MicOwnerState.ASR_LISTENING_WINDOW &&
          _ownerState.value != MicOwnerState.IDLE
        ) {
          wasMonitoringBeforePause = true
          stopCaptureInternal(MicOwnerState.PAUSED_AUDIO_FOCUS)
        }
      }
      AudioManager.AUDIOFOCUS_GAIN -> {
        val sc = activeScope
        if (wasMonitoringBeforePause && !pausedByCall && !pausedByExternalAsr && sc != null) {
          wasMonitoringBeforePause = false
          startMonitoring(sc)
        }
      }
    }
  }

  private var focusRequest: AudioFocusRequest? = null

  fun hasRecordPermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

  fun setTriggerSuppression(suppressed: Boolean, tailGuardMs: Long = 1100L) {
    knockMonitor.setTriggerSuppression(suppressed, tailGuardMs)
  }

  fun suppressTriggersFor(durationMs: Long) {
    knockMonitor.suppressTriggersFor(durationMs)
  }

  fun startMonitoring(scope: CoroutineScope) {
    activeScope = scope
    if (pausedByCall) {
      wasMonitoringBeforePause = true
      _ownerState.value = MicOwnerState.PAUSED_FOR_CALL
      return
    }
    if (pausedByExternalAsr) {
      wasMonitoringBeforeExternalAsr = true
      _ownerState.value = MicOwnerState.ASR_LISTENING_WINDOW
      return
    }
    if (!hasRecordPermission()) {
      _lastError.value = "Permiso RECORD_AUDIO requerido para el micrófono."
      _ownerState.value = MicOwnerState.ERROR
      knockMonitor.setMonitoringActive(false, _lastError.value)
      return
    }
    if (captureJob?.isActive == true) return

    requestAudioFocusCompat()
    _lastError.value = null
    knockMonitor.setMonitoringActive(true, null)
    _ownerState.value = MicOwnerState.WATCHING_KNOCK_VAD

    captureJob = scope.launch(Dispatchers.IO) {
      val sampleRate = 16000
      val minBuf = AudioRecord.getMinBufferSize(
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT
      ).coerceAtLeast(2048)

      var recorder: AudioRecord? = null
      try {
        recorder = AudioRecord(
          MediaRecorder.AudioSource.MIC,
          sampleRate,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
          minBuf
        )
        activeRecorder = recorder
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
          val msg = "No se pudo inicializar el micrófono en este teléfono."
          _lastError.value = msg
          _ownerState.value = MicOwnerState.ERROR
          knockMonitor.setMonitoringActive(false, msg)
          return@launch
        }

        recorder.startRecording()
        val frame = ShortArray(minBuf / 2)

        while (isActive && _ownerState.value != MicOwnerState.IDLE && !pausedByCall && !pausedByExternalAsr) {
          val read = recorder.read(frame, 0, frame.size)
          if (read > 0) {
            knockMonitor.processAudioFrame(frame, read, sampleRate)
            asrListener?.invoke(frame, read)

            val buf = sampleBuffer
            if (buf != null && buf.size < sampleTargetCount) {
              for (i in 0 until read) {
                if (buf.size < sampleTargetCount) buf.add(frame[i])
              }
            }
          }
        }
      } catch (_: SecurityException) {
        _lastError.value = "Permiso de micrófono denegado."
        _ownerState.value = MicOwnerState.ERROR
        knockMonitor.setMonitoringActive(false, _lastError.value)
      } catch (e: Exception) {
        _lastError.value = "Error de captura de audio: ${e.localizedMessage ?: "desconocido"}"
        _ownerState.value = MicOwnerState.ERROR
        knockMonitor.setMonitoringActive(false, _lastError.value)
      } finally {
        runCatching {
          recorder?.stop()
          recorder?.release()
        }
        if (activeRecorder === recorder) activeRecorder = null
      }
    }
  }

  /**
   * Releases AudioRecord hardware cleanly while Android SpeechRecognizer listens,
   * avoiding ERROR_AUDIO / mic lock on Galaxy J4 and companion devices.
   */
  fun pauseForExternalSpeechRecognizer() {
    wasMonitoringBeforeExternalAsr =
      (captureJob?.isActive == true ||
        wasMonitoringBeforePause ||
        wasMonitoringBeforeExternalAsr ||
        _ownerState.value == MicOwnerState.WATCHING_KNOCK_VAD ||
        _ownerState.value == MicOwnerState.ASR_LISTENING_WINDOW)
    pausedByExternalAsr = true
    asrListener = null
    stopCaptureInternal(MicOwnerState.ASR_LISTENING_WINDOW)
  }

  fun resumeAfterExternalSpeechRecognizer(scope: CoroutineScope? = activeScope) {
    val shouldResume = wasMonitoringBeforeExternalAsr
    pausedByExternalAsr = false
    wasMonitoringBeforeExternalAsr = false
    val sc = scope ?: activeScope
    if (shouldResume && !pausedByCall && sc != null && hasRecordPermission()) {
      startMonitoring(sc)
    } else if (_ownerState.value == MicOwnerState.ASR_LISTENING_WINDOW && !pausedByCall) {
      _ownerState.value = MicOwnerState.IDLE
    }
  }

  fun attachAsrSink(listener: ((ShortArray, Int) -> Unit)?) {
    asrListener = listener
    if (_ownerState.value != MicOwnerState.PAUSED_FOR_CALL &&
      _ownerState.value != MicOwnerState.IDLE &&
      !pausedByExternalAsr
    ) {
      _ownerState.value = if (listener != null) MicOwnerState.ASR_LISTENING_WINDOW else MicOwnerState.WATCHING_KNOCK_VAD
    }
  }

  suspend fun captureOneShotSamples(scope: CoroutineScope, durationMs: Long = 2200L): ShortArray? {
    if (!hasRecordPermission() || pausedByExternalAsr) return null
    val wasRunning = captureJob?.isActive == true
    if (!wasRunning) startMonitoring(scope)

    val list = ArrayList<Short>(((16000 * durationMs) / 1000L).toInt())
    sampleTargetCount = ((16000 * durationMs) / 1000L).toInt()
    sampleBuffer = list
    val prevState = _ownerState.value
    _ownerState.value = MicOwnerState.SAMPLE_CAPTURE

    return withContext(Dispatchers.IO) {
      val deadline = System.currentTimeMillis() + durationMs + 700L
      while (list.size < sampleTargetCount && System.currentTimeMillis() < deadline && !pausedByCall && !pausedByExternalAsr) {
        kotlinx.coroutines.delay(40L)
      }
      sampleBuffer = null
      if (_ownerState.value == MicOwnerState.SAMPLE_CAPTURE) {
        _ownerState.value = if (wasRunning) prevState else MicOwnerState.IDLE
      }
      if (!wasRunning && !pausedByExternalAsr) stopMonitoring()
      if (list.size >= 1600) list.toShortArray() else null
    }
  }

  fun onCallStarted() {
    pausedByCall = true
    if (captureJob?.isActive == true) {
      wasMonitoringBeforePause = true
      stopCaptureInternal(MicOwnerState.PAUSED_FOR_CALL)
    } else {
      _ownerState.value = MicOwnerState.PAUSED_FOR_CALL
    }
  }

  fun onCallEnded() {
    pausedByCall = false
    val sc = activeScope
    if ((wasMonitoringBeforePause || wasMonitoringBeforeExternalAsr) && !pausedByExternalAsr && sc != null) {
      wasMonitoringBeforePause = false
      startMonitoring(sc)
    } else if (_ownerState.value == MicOwnerState.PAUSED_FOR_CALL) {
      _ownerState.value = MicOwnerState.IDLE
    }
  }

  fun stopMonitoring() {
    wasMonitoringBeforePause = false
    wasMonitoringBeforeExternalAsr = false
    pausedByExternalAsr = false
    asrListener = null
    sampleBuffer = null
    stopCaptureInternal(MicOwnerState.IDLE)
    abandonAudioFocusCompat()
  }

  private fun stopCaptureInternal(targetState: MicOwnerState) {
    _ownerState.value = targetState
    knockMonitor.setMonitoringActive(false, _lastError.value)
    // AudioRecord.read() can block the IO coroutine. stop() unblocks it so the finally
    // block can release the hardware before Android SpeechRecognizer claims the mic.
    runCatching { activeRecorder?.stop() }
    captureJob?.cancel()
    captureJob = null
  }

  private fun requestAudioFocusCompat() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        )
        .setOnAudioFocusChangeListener(focusListener)
        .build()
      focusRequest = req
      audioManager.requestAudioFocus(req)
    } else {
      @Suppress("DEPRECATION")
      audioManager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
    }
  }

  private fun abandonAudioFocusCompat() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
      focusRequest = null
    } else {
      @Suppress("DEPRECATION")
      audioManager.abandonAudioFocus(focusListener)
    }
  }
}
