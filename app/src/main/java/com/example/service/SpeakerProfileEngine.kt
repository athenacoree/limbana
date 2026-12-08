package com.example.service

import com.example.data.db.VoiceProfileEntity
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class MfccAcousticSample(
  val mfccMean: FloatArray,
  val mfccVar: FloatArray,
  val rmsEnergy: Float,
  val voicedFrames: Int
)

data class SpeakerMatchResult(
  val matchedResidentId: Long?,
  val matchedResidentName: String?,
  val isKnownSpeaker: Boolean,
  val experimentalOnly: Boolean = true,
  val advisoryNote: String
)

/**
 * Optional & Experimental MFCC Speaker Identification Engine.
 * - Never active unless explicitly opted in.
 * - Uses 13-dim MFCC mean+variance cosine similarity with 2nd-best margin rejection.
 * - NEVER outputs misleading numeric percentages; returns either clear match or "Voz no identificada".
 * - NEVER required to attend any visit.
 */
class SpeakerProfileEngine(
  private val captureCoordinator: AudioCaptureCoordinator? = null
) {
  companion object {
    const val NUM_MFCC = 13
    const val NUM_MEL_FILTERS = 26
    const val FFT_SIZE = 512
    const val FRAME_SIZE = 400 // 25ms @ 16kHz
    const val HOP_SIZE = 160   // 10ms @ 16kHz
    const val MIN_COSINE_MATCH = 0.87f
    const val MIN_SECOND_BEST_MARGIN = 0.045f
  }

  suspend fun captureExperimentalSample(
    scope: kotlinx.coroutines.CoroutineScope,
    durationMs: Long = 2400L
  ): MfccAcousticSample? {
    val pcm = captureCoordinator?.captureOneShotSamples(scope, durationMs) ?: return null
    return extractMfccSample(pcm, 16000)
  }

  fun extractMfccSample(samples: ShortArray, sampleRate: Int = 16000): MfccAcousticSample? {
    if (samples.size < FRAME_SIZE * 4) return null

    val melBank = buildMelFilterBank(sampleRate, FFT_SIZE, NUM_MEL_FILTERS)
    val frameVectors = mutableListOf<FloatArray>()
    var globalEnergySum = 0.0

    var offset = 0
    while (offset + FRAME_SIZE <= samples.size) {
      var frameSq = 0.0
      for (i in 0 until FRAME_SIZE) {
        val x = samples[offset + i].toDouble() / 32768.0
        frameSq += x * x
      }
      val frameRms = sqrt(frameSq / FRAME_SIZE)
      globalEnergySum += frameRms

      // Voiced-only frame gate (avoids training on background silence/fan noise)
      if (frameRms >= 0.015) {
        val windowed = DoubleArray(FFT_SIZE)
        for (i in 0 until FRAME_SIZE) {
          val s = samples[offset + i].toDouble() / 32768.0
          val prev = if (offset + i > 0) samples[offset + i - 1].toDouble() / 32768.0 else s
          val preEmph = s - 0.97 * prev
          val hamming = 0.54 - 0.46 * cos(2.0 * PI * i / (FRAME_SIZE - 1))
          windowed[i] = preEmph * hamming
        }
        val powerSpec = computePowerSpectrum(windowed)
        val melEnergies = DoubleArray(NUM_MEL_FILTERS) { m ->
          var sum = 1e-10
          val weights = melBank[m]
          for (k in weights.indices) {
            sum += powerSpec[k] * weights[k]
          }
          ln(sum)
        }
        val mfcc = computeDct(melEnergies, NUM_MFCC)
        frameVectors.add(mfcc)
      }
      offset += HOP_SIZE
    }

    if (frameVectors.size < 8) return null

    val mean = FloatArray(NUM_MFCC)
    val variance = FloatArray(NUM_MFCC)
    for (vec in frameVectors) {
      for (c in 0 until NUM_MFCC) mean[c] += vec[c]
    }
    for (c in 0 until NUM_MFCC) mean[c] /= frameVectors.size.toFloat()

    for (vec in frameVectors) {
      for (c in 0 until NUM_MFCC) {
        val diff = vec[c] - mean[c]
        variance[c] += diff * diff
      }
    }
    for (c in 0 until NUM_MFCC) variance[c] = (variance[c] / frameVectors.size.toFloat()).coerceAtLeast(0.01f)

    val meanRms = (globalEnergySum / ((samples.size - FRAME_SIZE) / HOP_SIZE + 1)).toFloat()
    return MfccAcousticSample(
      mfccMean = mean,
      mfccVar = variance,
      rmsEnergy = meanRms,
      voicedFrames = frameVectors.size
    )
  }

  fun identifyExperimentalSpeaker(
    sample: MfccAcousticSample?,
    profiles: List<VoiceProfileEntity>,
    featureEnabled: Boolean
  ): SpeakerMatchResult {
    if (!featureEnabled) {
      return SpeakerMatchResult(
        matchedResidentId = null,
        matchedResidentName = null,
        isKnownSpeaker = false,
        advisoryNote = "Identificación acústica experimental desactivada"
      )
    }
    val validProfiles = profiles.filter { it.isExperimentalOptIn && it.mfccMeanJson.isNotBlank() }
    if (sample == null || validProfiles.isEmpty()) {
      return SpeakerMatchResult(
        matchedResidentId = null,
        matchedResidentName = null,
        isKnownSpeaker = false,
        advisoryNote = if (validProfiles.isEmpty()) "Sin perfiles MFCC opt-in" else "Voz no identificada (señal insuficiente)"
      )
    }

    val ranked = validProfiles.mapNotNull { profile ->
      val profMean = decodeFloatArray(profile.mfccMeanJson) ?: return@mapNotNull null
      val profVar = decodeFloatArray(profile.mfccVarJson) ?: FloatArray(NUM_MFCC) { 1f }
      if (profMean.size != NUM_MFCC) return@mapNotNull null
      val cosine = cosineSimilarity(sample.mfccMean, profMean)
      val diagDist = varianceNormalizedDistance(sample.mfccMean, profMean, profVar)
      Triple(profile, cosine, diagDist)
    }.sortedByDescending { it.second }

    if (ranked.isEmpty()) {
      return SpeakerMatchResult(null, null, false, advisoryNote = "Voz no identificada")
    }

    val best = ranked.first()
    val secondCos = ranked.getOrNull(1)?.second ?: -1f
    val marginOk = (best.second - secondCos) >= MIN_SECOND_BEST_MARGIN
    val qualityOk = best.second >= MIN_COSINE_MATCH && best.third <= 1.85f

    return if (qualityOk && marginOk) {
      SpeakerMatchResult(
        matchedResidentId = best.first.residentId,
        matchedResidentName = best.first.residentName,
        isKnownSpeaker = true,
        advisoryNote = "Coincidencia acústica orientativa (experimental): ${best.first.residentName}"
      )
    } else {
      SpeakerMatchResult(
        matchedResidentId = null,
        matchedResidentName = null,
        isKnownSpeaker = false,
        advisoryNote = "Voz no identificada (coincidencia incierta rechazada)"
      )
    }
  }

  fun encodeFloatArray(arr: FloatArray): String =
    arr.joinToString(prefix = "[", postfix = "]", separator = ",")

  fun decodeFloatArray(json: String): FloatArray? = runCatching {
    val clean = json.trim().removePrefix("[").removeSuffix("]").trim()
    if (clean.isEmpty()) return@runCatching null
    clean.split(",").map { it.trim().toFloat() }.toFloatArray()
  }.getOrNull()

  private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
    var dot = 0.0
    var normA = 0.0
    var normB = 0.0
    for (i in 0 until minOf(a.size, b.size)) {
      dot += a[i] * b[i]
      normA += a[i] * a[i]
      normB += b[i] * b[i]
    }
    val denom = sqrt(normA) * sqrt(normB)
    return if (denom > 1e-8) (dot / denom).toFloat() else 0f
  }

  private fun varianceNormalizedDistance(a: FloatArray, b: FloatArray, varB: FloatArray): Float {
    var sum = 0.0
    for (i in 0 until minOf(a.size, b.size)) {
      val diff = a[i] - b[i]
      val v = varB[i].coerceAtLeast(0.05f)
      sum += (diff * diff) / v
    }
    return sqrt(sum / a.size).toFloat()
  }

  private fun buildMelFilterBank(sampleRate: Int, fftSize: Int, numFilters: Int): Array<DoubleArray> {
    val bins = fftSize / 2 + 1
    fun hzToMel(hz: Double) = 2595.0 * log10(1.0 + hz / 700.0)
    fun melToHz(mel: Double) = 700.0 * (10.0.pow(mel / 2595.0) - 1.0)

    val lowMel = hzToMel(80.0)
    val highMel = hzToMel((sampleRate / 2.0).coerceAtMost(7600.0))
    val melPoints = DoubleArray(numFilters + 2) { idx ->
      lowMel + (highMel - lowMel) * idx / (numFilters + 1)
    }
    val binPoints = IntArray(numFilters + 2) { idx ->
      val hz = melToHz(melPoints[idx])
      ((fftSize + 1) * hz / sampleRate).toInt().coerceIn(0, bins - 1)
    }

    return Array(numFilters) { m ->
      val filter = DoubleArray(bins)
      val left = binPoints[m]
      val center = binPoints[m + 1]
      val right = binPoints[m + 2]
      for (k in left until center) {
        if (center > left) filter[k] = (k - left).toDouble() / (center - left)
      }
      for (k in center..right) {
        if (right > center) filter[k] = (right - k).toDouble() / (right - center)
      }
      filter
    }
  }

  private fun computeDct(melLogs: DoubleArray, numCepstra: Int): FloatArray {
    val n = melLogs.size
    return FloatArray(numCepstra) { c ->
      val k = c + 1 // skip c0 energy to reduce volume sensitivity
      var sum = 0.0
      for (i in 0 until n) {
        sum += melLogs[i] * cos(PI * k * (i + 0.5) / n)
      }
      (sum * sqrt(2.0 / n)).toFloat()
    }
  }

  private fun computePowerSpectrum(realInput: DoubleArray): DoubleArray {
    val n = realInput.size
    val real = realInput.copyOf()
    val imag = DoubleArray(n)

    // Bit-reversal permutation
    var j = 0
    for (i in 1 until n) {
      var bit = n shr 1
      while (j and bit != 0) {
        j = j xor bit
        bit = bit shr 1
      }
      j = j xor bit
      if (i < j) {
        val tmpR = real[i]; real[i] = real[j]; real[j] = tmpR
      }
    }

    // Cooley-Tukey radix-2 FFT
    var len = 2
    while (len <= n) {
      val ang = -2.0 * PI / len
      val wlenR = cos(ang)
      val wlenI = sin(ang)
      var i = 0
      while (i < n) {
        var wR = 1.0
        var wI = 0.0
        for (k in 0 until len / 2) {
          val uR = real[i + k]
          val uI = imag[i + k]
          val vR = real[i + k + len / 2] * wR - imag[i + k + len / 2] * wI
          val vI = real[i + k + len / 2] * wI + imag[i + k + len / 2] * wR
          real[i + k] = uR + vR
          imag[i + k] = uI + vI
          real[i + k + len / 2] = uR - vR
          imag[i + k + len / 2] = uI - vI
          val nextWR = wR * wlenR - wI * wlenI
          wI = wR * wlenI + wI * wlenR
          wR = nextWR
        }
        i += len
      }
      len = len shl 1
    }

    val bins = n / 2 + 1
    return DoubleArray(bins) { k -> (real[k] * real[k] + imag[k] * imag[k]) / n }
  }
}
