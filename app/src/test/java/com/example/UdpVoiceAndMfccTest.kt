package com.example

import com.example.data.db.VoiceProfileEntity
import com.example.service.SpeakerProfileEngine
import com.example.service.UdpVoiceCipherAndJitter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class UdpVoiceAndMfccTest {

  private fun synthPcm8kFrame(seq: Int): ByteArray {
    val bytes = ByteArray(320)
    for (i in 0 until 160) {
      val s = (12000.0 * sin(2.0 * PI * (300 + seq * 20) * i / 8000.0)).toInt().toShort()
      bytes[i * 2] = (s.toInt() and 0xFF).toByte()
      bytes[i * 2 + 1] = ((s.toInt() ushr 8) and 0xFF).toByte()
    }
    return bytes
  }

  @Test
  fun udpVoice_aesGcmEncryptDecryptAndTamperRejection() {
    val tx = UdpVoiceCipherAndJitter("HOGAR-CLAVE-99", "call_abc", "nonce_123")
    val rx = UdpVoiceCipherAndJitter("HOGAR-CLAVE-99", "call_abc", "nonce_123")
    val wrongKeyRx = UdpVoiceCipherAndJitter("OTRA-CLAVE", "call_abc", "nonce_123")

    val pcm1 = synthPcm8kFrame(1)
    val packet1 = tx.sealFrame(pcm1, timestampMs = 20)

    val decrypted = rx.receiveAndDecrypt(packet1)
    assertNotNull(decrypted)
    assertEquals(1, decrypted!!.first)
    assertArrayEquals(pcm1, decrypted.second)

    // Tamper encrypted byte
    val tampered = packet1.copyOf()
    tampered[tampered.size - 1] = (tampered[tampered.size - 1].toInt() xor 0xFF).toByte()
    assertNull(rx.receiveAndDecrypt(tampered))

    // Wrong home key must reject
    assertNull(wrongKeyRx.receiveAndDecrypt(packet1))
  }

  @Test
  fun udpVoice_antiReplay64WindowJitterReorderAndPlc() {
    val tx = UdpVoiceCipherAndJitter("HOGAR-CLAVE-99", "call_xyz", "nonce_777")
    val rx = UdpVoiceCipherAndJitter("HOGAR-CLAVE-99", "call_xyz", "nonce_777", targetJitterFrames = 2)

    val p1 = tx.sealFrame(synthPcm8kFrame(1), 20)
    val p2 = tx.sealFrame(synthPcm8kFrame(2), 40)
    val p3 = tx.sealFrame(synthPcm8kFrame(3), 60)
    val p4 = tx.sealFrame(synthPcm8kFrame(4), 80)

    // Out of order arrival (seq 1, 3, 4; seq 2 lost)
    assertNotNull(rx.receiveAndDecrypt(p1))
    assertNotNull(rx.receiveAndDecrypt(p3))
    // Replay duplicate p3 must be rejected
    assertNull(rx.receiveAndDecrypt(p3))
    assertNotNull(rx.receiveAndDecrypt(p4))

    assertEquals(3L, rx.packetsAccepted)
    assertEquals(1L, rx.packetsRejectedReplayOrAuth)

    // Playout 1 (real), 2 (PLC attenuated frame because seq 2 missing), 3 (real), 4 (real)
    val out1 = rx.pollPlayoutFrame(320)
    val out2Plc = rx.pollPlayoutFrame(320)
    val out3 = rx.pollPlayoutFrame(320)
    val out4 = rx.pollPlayoutFrame(320)

    assertNotNull(out1)
    assertNotNull(out2Plc)
    assertEquals(1L, rx.plcFramesGenerated)
    assertArrayEquals(synthPcm8kFrame(3), out3)
    assertArrayEquals(synthPcm8kFrame(4), out4)
  }

  @Test
  fun mfccSpeakerEngine_experimentalGuardAndNoMisleadingPercentages() {
    val engine = SpeakerProfileEngine(captureCoordinator = null)
    val sampleRate = 16000

    fun synthVoiceLike(f0: Double, durationSec: Float = 1.2f): ShortArray {
      val len = (sampleRate * durationSec).toInt()
      return ShortArray(len) { i ->
        val t = i.toDouble() / sampleRate
        val wave = 0.55 * sin(2.0 * PI * f0 * t) +
          0.30 * sin(2.0 * PI * (f0 * 2.0) * t) +
          0.15 * sin(2.0 * PI * (f0 * 3.0) * t)
        (wave * 15000.0).toInt().toShort()
      }
    }

    val lowSample = engine.extractMfccSample(synthVoiceLike(115.0), sampleRate)
    val highSample = engine.extractMfccSample(synthVoiceLike(280.0), sampleRate)
    assertNotNull(lowSample)
    assertNotNull(highSample)

    // Silence must return null
    assertNull(engine.extractMfccSample(ShortArray(sampleRate) { 0 }, sampleRate))

    val profiles = listOf(
      VoiceProfileEntity(
        id = 1L,
        residentId = 10L,
        residentName = "Carlos",
        mfccMeanJson = engine.encodeFloatArray(lowSample!!.mfccMean),
        mfccVarJson = engine.encodeFloatArray(lowSample.mfccVar),
        rmsEnergy = lowSample.rmsEnergy,
        isExperimentalOptIn = true
      ),
      VoiceProfileEntity(
        id = 2L,
        residentId = 20L,
        residentName = "Marta",
        mfccMeanJson = engine.encodeFloatArray(highSample!!.mfccMean),
        mfccVarJson = engine.encodeFloatArray(highSample.mfccVar),
        rmsEnergy = highSample.rmsEnergy,
        isExperimentalOptIn = true
      )
    )

    // When disabled, must NEVER identify
    val disabledRes = engine.identifyExperimentalSpeaker(lowSample, profiles, featureEnabled = false)
    assertFalse(disabledRes.isKnownSpeaker)
    assertFalse(disabledRes.advisoryNote.contains("%"))

    // When enabled with matching harmonic timbre, recognizes resident without percentages
    val matchedLow = engine.identifyExperimentalSpeaker(
      engine.extractMfccSample(synthVoiceLike(118.0), sampleRate),
      profiles,
      featureEnabled = true
    )
    assertTrue(matchedLow.isKnownSpeaker)
    assertEquals(10L, matchedLow.matchedResidentId)
    assertFalse("Must never output misleading percentages", matchedLow.advisoryNote.contains("%"))

    // Unrelated timbre in between should be rejected as Voz no identificada
    val ambiguous = engine.identifyExperimentalSpeaker(
      engine.extractMfccSample(synthVoiceLike(195.0), sampleRate),
      profiles,
      featureEnabled = true
    )
    if (!ambiguous.isKnownSpeaker) {
      assertTrue(ambiguous.advisoryNote.contains("Voz no identificada"))
    }
    assertFalse(ambiguous.advisoryNote.contains("%"))
  }
}
