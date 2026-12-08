package com.example.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.example.data.db.VoiceProfileEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

data class AcousticFeatureVector(
  val avgPitchHz: Float,
  val spectralCentroid: Float,
  val rmsEnergy: Float
)

data class SpeakerMatchResult(
  val matchedResidentId: Long?,
  val matchedResidentName: String?,
  val confidencePercent: Int,
  val isKnownSpeaker: Boolean,
  val advisoryNote: String
)

class SpeakerProfileEngine(private val context: Context) {

  fun hasMicPermission(): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

  suspend fun captureAcousticSample(durationMs: Long = 2200L): AcousticFeatureVector? = withContext(Dispatchers.IO) {
    if (!hasMicPermission()) return@withContext null
    val sampleRate = 16000
    val minBuf = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(2048)
    var recorder: AudioRecord? = null
    try {
      recorder = AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf)
      if (recorder.state != AudioRecord.STATE_INITIALIZED) return@withContext null
      recorder.startRecording()

      val totalSamplesNeeded = ((sampleRate * durationMs) / 1000L).toInt()
      val collected = ArrayList<Short>(totalSamplesNeeded)
      val chunk = ShortArray(minBuf / 2)
      while (collected.size < totalSamplesNeeded) {
        val read = recorder.read(chunk, 0, chunk.size)
        if (read <= 0) break
        for (i in 0 until read) {
          if (collected.size < totalSamplesNeeded) collected.add(chunk[i])
        }
      }
      extractFeatures(collected.toShortArray(), sampleRate)
    } catch (_: SecurityException) {
      null
    } catch (_: Exception) {
      null
    } finally {
      runCatching {
        recorder?.stop()
        recorder?.release()
      }
    }
  }

  fun extractFeatures(samples: ShortArray, sampleRate: Int): AcousticFeatureVector? {
    if (samples.size < 1024) return null
    var sumSq = 0.0
    var zeroCrossings = 0
    var diffEnergy = 0.0

    for (i in 1 until samples.size) {
      val prev = samples[i - 1].toDouble() / 32768.0
      val cur = samples[i].toDouble() / 32768.0
      sumSq += cur * cur
      if ((prev >= 0 && cur < 0) || (prev < 0 && cur >= 0)) zeroCrossings++
      diffEnergy += abs(cur - prev)
    }

    val rms = sqrt(sumSq / samples.size).toFloat()
    if (rms < 0.008f) return null // silence

    // Zero-crossing fundamental estimate bounded to speech band, paired with spectral brightness proxy
    val zcrHz = ((zeroCrossings.toFloat() / 2f) * sampleRate / samples.size).coerceIn(75f, 360f)
    val brightness = (diffEnergy / (samples.size * (rms + 0.0001))).toFloat().coerceIn(0.05f, 2.5f)
    return AcousticFeatureVector(avgPitchHz = zcrHz, spectralCentroid = brightness, rmsEnergy = rms)
  }

  fun identifySpeaker(
    sample: AcousticFeatureVector?,
    profiles: List<VoiceProfileEntity>
  ): SpeakerMatchResult {
    if (sample == null || profiles.isEmpty()) {
      return SpeakerMatchResult(
        matchedResidentId = null,
        matchedResidentName = null,
        confidencePercent = 0,
        isKnownSpeaker = false,
        advisoryNote = if (profiles.isEmpty()) "Sin perfiles de voz registrados" else "Voz no identificada (señal débil)"
      )
    }

    var bestProfile: VoiceProfileEntity? = null
    var bestDistance = Float.MAX_VALUE

    for (profile in profiles) {
      val pitchDiff = abs(sample.avgPitchHz - profile.avgPitchHz) / 140f
      val centroidDiff = abs(sample.spectralCentroid - profile.spectralCentroid) / 0.8f
      val dist = sqrt(pitchDiff * pitchDiff + centroidDiff * centroidDiff)
      if (dist < bestDistance) {
        bestDistance = dist
        bestProfile = profile
      }
    }

    val confidence = (exp(-bestDistance * 1.45) * 100.0).toInt().coerceIn(0, 99)
    return if (bestProfile != null && confidence >= 62) {
      SpeakerMatchResult(
        matchedResidentId = bestProfile.residentId,
        matchedResidentName = bestProfile.residentName,
        confidencePercent = confidence,
        isKnownSpeaker = true,
        advisoryNote = "Voz compatible con ${bestProfile.residentName} ($confidence% - solo orientativo)"
      )
    } else {
      SpeakerMatchResult(
        matchedResidentId = null,
        matchedResidentName = null,
        confidencePercent = confidence,
        isKnownSpeaker = false,
        advisoryNote = "Voz desconocida o sin coincidencia suficiente ($confidence%)"
      )
    }
  }
}
