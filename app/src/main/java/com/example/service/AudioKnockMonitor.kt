package com.example.service

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.sqrt

data class KnockEvent(
  val peakLevel: Float,
  val crestFactor: Float,
  val knockCount: Int,
  val timestampMillis: Long = System.currentTimeMillis()
)

data class SpeechOnsetEvent(
  val rmsLevel: Float,
  val zcrHz: Float,
  val timestampMillis: Long = System.currentTimeMillis()
)

/**
 * Calibrated knock transient + Voice Activity Detector (VAD) fed by AudioCaptureCoordinator.
 * Distinguishes short impulsive door knocks (high crest factor + sharp rise over ambient EMA)
 * from sustained TV/music/fan noise, and signals both knocks and sustained human speech onset.
 */
class AudioKnockMonitor {
  private val _isMonitoring = MutableStateFlow(false)
  val isMonitoring: StateFlow<Boolean> = _isMonitoring.asStateFlow()

  private val _currentLevel = MutableStateFlow(0f)
  val currentLevel: StateFlow<Float> = _currentLevel.asStateFlow()

  private val _vadActive = MutableStateFlow(false)
  val vadActive: StateFlow<Boolean> = _vadActive.asStateFlow()

  private val _waveformBars = MutableStateFlow(List(28) { 0.08f })
  val waveformBars: StateFlow<List<Float>> = _waveformBars.asStateFlow()

  private val _lastError = MutableStateFlow<String?>(null)
  val lastError: StateFlow<String?> = _lastError.asStateFlow()

  private val _knockEvents = MutableSharedFlow<KnockEvent>(extraBufferCapacity = 8)
  val knockEvents: SharedFlow<KnockEvent> = _knockEvents.asSharedFlow()

  private val _speechOnsetEvents = MutableSharedFlow<SpeechOnsetEvent>(extraBufferCapacity = 8)
  val speechOnsetEvents: SharedFlow<SpeechOnsetEvent> = _speechOnsetEvents.asSharedFlow()

  @Volatile private var sensitivity: Float = 0.65f
  @Volatile private var cooldownMillis: Long = 6000L
  @Volatile private var triggersSuppressedUntilMs: Long = 0L
  @Volatile private var triggersSuppressedActive: Boolean = false

  private var ambientEma = 0.025f
  private var sustainedLoudMs = 0L
  private var lastPeakTime = 0L
  private var knockBurstCount = 0
  private var lastBurstEmission = 0L
  private var lastSpeechEmission = 0L
  private var vadFrames = 0
  private val bars = MutableList(28) { 0.08f }

  fun updateSensitivity(value: Float) {
    sensitivity = value.coerceIn(0.15f, 1.0f)
  }

  fun updateCooldownSeconds(seconds: Int) {
    cooldownMillis = (seconds.coerceIn(3, 20) * 1000L)
  }

  /**
   * Prevents LIBIAMA's own speaker playback or active ASR window from falsely triggering
   * a new knock or speech episode, adding a short acoustic tail guard once released.
   */
  fun setTriggerSuppression(suppressed: Boolean, tailGuardMs: Long = 1100L) {
    val wasSuppressed = triggersSuppressedActive
    triggersSuppressedActive = suppressed
    if (suppressed) {
      vadFrames = 0
      _vadActive.value = false
    } else if (wasSuppressed) {
      triggersSuppressedUntilMs = System.currentTimeMillis() + tailGuardMs
      vadFrames = 0
      _vadActive.value = false
    }
  }

  fun suppressTriggersFor(durationMs: Long) {
    triggersSuppressedUntilMs = maxOf(
      triggersSuppressedUntilMs,
      System.currentTimeMillis() + durationMs.coerceAtLeast(0L)
    )
    vadFrames = 0
    _vadActive.value = false
  }

  fun setMonitoringActive(active: Boolean, error: String? = null) {
    _isMonitoring.value = active
    _lastError.value = error
    if (!active) {
      _currentLevel.value = 0f
      _vadActive.value = false
      vadFrames = 0
    }
  }

  fun processAudioFrame(samples: ShortArray, count: Int, sampleRate: Int = 16000) {
    if (count <= 0 || !_isMonitoring.value) return

    var sumSq = 0.0
    var peak = 0
    var zeroCrossings = 0
    for (i in 0 until count) {
      val s = samples[i].toInt()
      val absS = abs(s)
      if (absS > peak) peak = absS
      sumSq += (s * s).toDouble()
      if (i > 0) {
        val prev = samples[i - 1].toInt()
        if ((prev >= 0 && s < 0) || (prev < 0 && s >= 0)) zeroCrossings++
      }
    }

    val rms = sqrt(sumSq / count).toFloat() / 32768f
    val peakNorm = (peak / 32768f).coerceIn(0f, 1f)
    val crestFactor = if (rms > 0.001f) (peakNorm / rms) else 1f
    val displayLevel = (rms * 3.4f).coerceIn(0.02f, 1f)
    val frameMs = ((count.toFloat() / sampleRate) * 1000f).toLong().coerceAtLeast(15L)

    _currentLevel.value = displayLevel
    bars.removeAt(0)
    bars.add(displayLevel)
    _waveformBars.value = bars.toList()

    // Speech-band VAD check (typical voice ZCR 55-460 Hz & energy clearly over noise floor)
    val zcrHz = (zeroCrossings.toFloat() / 2f) * sampleRate / count
    val speechRmsThreshold = (ambientEma * 1.75f).coerceAtLeast(0.012f)
    val isSpeechEnergy = rms > speechRmsThreshold && zcrHz in 55f..460f
    if (isSpeechEnergy) {
      vadFrames = (vadFrames + 1).coerceAtMost(24)
    } else {
      vadFrames = (vadFrames - 1).coerceAtLeast(0)
    }
    _vadActive.value = vadFrames >= 2

    val now = System.currentTimeMillis()
    val triggersAllowed = !triggersSuppressedActive && now >= triggersSuppressedUntilMs

    // Emit speech onset event when sustained voice speaks directly without knocking
    if (triggersAllowed && vadFrames >= 4 && (now - lastSpeechEmission) > cooldownMillis) {
      lastSpeechEmission = now
      _speechOnsetEvents.tryEmit(
        SpeechOnsetEvent(
          rmsLevel = rms,
          zcrHz = zcrHz,
          timestampMillis = now
        )
      )
    }

    // Continuous music / TV guard: sustained loud audio > 420ms raises ambient baseline and suppresses knock triggers
    if (rms > 0.085f && crestFactor < 3.1f) {
      sustainedLoudMs += frameMs
    } else {
      sustainedLoudMs = (sustainedLoudMs - frameMs).coerceAtLeast(0L)
    }
    val tvOrMusicLikely = sustainedLoudMs >= 420L

    val dynamicThreshold = (0.78f - sensitivity * 0.64f).coerceIn(0.12f, 0.70f)
    val isImpulsiveKnock = triggersAllowed &&
      !tvOrMusicLikely &&
      peakNorm > dynamicThreshold &&
      peakNorm > (ambientEma * 2.8f) &&
      crestFactor >= 2.8f

    if (isImpulsiveKnock && (now - lastPeakTime) > 150L) {
      if (now - lastPeakTime < 2500L) {
        knockBurstCount++
      } else {
        knockBurstCount = 1
      }
      lastPeakTime = now

      if ((knockBurstCount >= 2 || peakNorm > (dynamicThreshold + 0.22f)) &&
        (now - lastBurstEmission) > cooldownMillis
      ) {
        lastBurstEmission = now
        _knockEvents.tryEmit(
          KnockEvent(
            peakLevel = peakNorm,
            crestFactor = crestFactor,
            knockCount = knockBurstCount,
            timestampMillis = now
          )
        )
      }
    } else if (!isSpeechEnergy) {
      ambientEma = (ambientEma * 0.94f + rms * 0.06f).coerceIn(0.01f, 0.35f)
    }
  }
}
