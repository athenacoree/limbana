package com.example.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sqrt

data class KnockEvent(
  val peakLevel: Float,
  val knockCount: Int,
  val timestampMillis: Long = System.currentTimeMillis()
)

class AudioKnockMonitor(private val context: Context) {
  private val _isMonitoring = MutableStateFlow(false)
  val isMonitoring: StateFlow<Boolean> = _isMonitoring.asStateFlow()

  private val _currentLevel = MutableStateFlow(0f)
  val currentLevel: StateFlow<Float> = _currentLevel.asStateFlow()

  private val _waveformBars = MutableStateFlow(List(28) { 0.08f })
  val waveformBars: StateFlow<List<Float>> = _waveformBars.asStateFlow()

  private val _lastError = MutableStateFlow<String?>(null)
  val lastError: StateFlow<String?> = _lastError.asStateFlow()

  private val _knockEvents = MutableSharedFlow<KnockEvent>(extraBufferCapacity = 8)
  val knockEvents: SharedFlow<KnockEvent> = _knockEvents.asSharedFlow()

  private var monitorJob: Job? = null
  private var sensitivity: Float = 0.65f

  fun updateSensitivity(value: Float) {
    sensitivity = value.coerceIn(0.15f, 1.0f)
  }

  fun hasRecordPermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

  fun start(scope: CoroutineScope) {
    if (_isMonitoring.value) return
    if (!hasRecordPermission()) {
      _lastError.value = "Permiso de micrófono requerido para detectar golpes."
      return
    }
    _lastError.value = null
    monitorJob = scope.launch(Dispatchers.IO) {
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
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
          _lastError.value = "No se pudo inicializar el micrófono en este dispositivo."
          return@launch
        }

        recorder.startRecording()
        _isMonitoring.value = true

        val buffer = ShortArray(minBuf / 2)
        var lastPeakTime = 0L
        var knockBurstCount = 0
        var lastBurstEmission = 0L
        var ambientEma = 0.03f
        val bars = MutableList(28) { 0.08f }

        while (isActive && _isMonitoring.value) {
          val read = recorder.read(buffer, 0, buffer.size)
          if (read > 0) {
            var sumSq = 0.0
            var peak = 0
            for (i in 0 until read) {
              val s = buffer[i].toInt()
              val absS = abs(s)
              if (absS > peak) peak = absS
              sumSq += (s * s).toDouble()
            }
            val rms = sqrt(sumSq / read).toFloat() / 32768f
            val peakNorm = (peak / 32768f).coerceIn(0f, 1f)
            val displayLevel = (rms * 3.2f).coerceIn(0.02f, 1f)

            _currentLevel.value = displayLevel
            bars.removeAt(0)
            bars.add(displayLevel)
            _waveformBars.value = bars.toList()

            // Adaptive knock transient threshold: higher sensitivity -> lower trigger threshold
            val dynamicThreshold = (1.12f - sensitivity * 0.78f).coerceIn(0.18f, 0.85f)
            val now = System.currentTimeMillis()
            val isTransientSpike = peakNorm > dynamicThreshold && peakNorm > (ambientEma * 3.0f)

            if (isTransientSpike && (now - lastPeakTime) > 180L) {
              if (now - lastPeakTime < 1600L) {
                knockBurstCount++
              } else {
                knockBurstCount = 1
              }
              lastPeakTime = now

              if ((knockBurstCount >= 2 || peakNorm > (dynamicThreshold + 0.14f)) && (now - lastBurstEmission) > 2200L) {
                lastBurstEmission = now
                _knockEvents.tryEmit(KnockEvent(peakLevel = peakNorm, knockCount = knockBurstCount, timestampMillis = now))
              }
            } else {
              ambientEma = ambientEma * 0.94f + rms * 0.06f
            }
          }
        }
      } catch (e: SecurityException) {
        _lastError.value = "Permiso de micrófono denegado."
      } catch (e: Exception) {
        _lastError.value = "Error de micrófono: ${e.localizedMessage ?: "desconocido"}"
      } finally {
        _isMonitoring.value = false
        _currentLevel.value = 0f
        runCatching {
          recorder?.stop()
          recorder?.release()
        }
      }
    }
  }

  fun stop() {
    _isMonitoring.value = false
    monitorJob?.cancel()
    monitorJob = null
  }
}
