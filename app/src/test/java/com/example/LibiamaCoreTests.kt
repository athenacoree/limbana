package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.PhraseTriggerEntity
import com.example.data.db.ResidentEntity
import com.example.data.db.VoiceProfileEntity
import com.example.data.model.AudioSituation
import com.example.service.DeviceCapabilityProfiler
import com.example.service.SecurityAuthManager
import com.example.service.SpeakerProfileEngine
import com.example.service.VoicePhraseEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LibiamaCoreTests {

  @Test
  fun securityAuthManager_hmacAntiReplayAndSmsChecks() {
    val auth = SecurityAuthManager()
    val secret = "LIBIAMA-SECRET-2026"
    val nonce = auth.generateNonce()
    val ts = System.currentTimeMillis()
    val payload = "CALL_INVITE|c1|Visitante|Marta|$nonce|$ts"
    val sig = auth.signPayload(secret, payload)

    assertTrue(auth.verifyLanPacket(secret, payload, sig, nonce, ts))
    // Replay same nonce must fail
    assertFalse(auth.verifyLanPacket(secret, payload, sig, nonce, ts))
    // Tampered signature must fail
    assertFalse(auth.verifyLanPacket(secret, payload, "0000bad", auth.generateNonce(), ts))

    // SMS duplicate protection & token verification
    assertFalse(auth.isSmsDuplicate("+525511223344", "LIBIAMA ABRIR1"))
    assertTrue(auth.isSmsDuplicate("+525511223344", "LIBIAMA ABRIR1"))
    assertTrue(auth.verifySmsTokenIfRequired("LIBIAMA-SECRET-2026 AVISO", secret, true))
    assertFalse(auth.verifySmsTokenIfRequired("SOLO AVISO", secret, true))
  }

  @Test
  fun voicePhraseEngine_matchesNaturalIntentsAndResidents() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val engine = VoicePhraseEngine(context)

    val marta = ResidentEntity(
      id = 7L,
      name = "Marta López",
      roleLabel = "Mamá",
      phoneNumber = "+525500001111",
      voiceAliases = "Martita, señora Marta"
    )
    val customTrigger = PhraseTriggerEntity(
      id = 1L,
      phrase = "lectura de medidor",
      intentGroup = "SERVICIO_TECNICO",
      targetResidentId = null,
      situation = AudioSituation.ENTREGA_PAQUETE
    )

    val resPackage = engine.matchTranscript("Hola, vengo a entregar un paquete de correo", listOf(customTrigger), listOf(marta))
    assertEquals("ENTREGA_PAQUETERIA", resPackage.detectedIntent)
    assertEquals(AudioSituation.ENTREGA_PAQUETE, resPackage.suggestedSituation)

    val resPerson = engine.matchTranscript("Buenas tardes, busco a Martita por favor", listOf(customTrigger), listOf(marta))
    assertEquals("SOLICITUD_PERSONA", resPerson.detectedIntent)
    assertEquals(7L, resPerson.matchedResident?.id)

    val resUrgent = engine.matchTranscript("Es una emergencia urgente necesito ayuda", emptyList(), listOf(marta))
    assertEquals("URGENCIA", resUrgent.detectedIntent)
    assertEquals(AudioSituation.EMERGENCIA, resUrgent.suggestedSituation)

    val resCustom = engine.matchTranscript("Venimos para la lectura de medidor", listOf(customTrigger), emptyList())
    assertEquals("SERVICIO_TECNICO", resCustom.detectedIntent)
  }

  @Test
  fun speakerProfileEngine_separatesDistinctAcousticFrequencies() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val engine = SpeakerProfileEngine(context)
    val sampleRate = 16000

    fun synthSine(freqHz: Double, amp: Double = 12000.0): ShortArray {
      return ShortArray(sampleRate) { i ->
        (amp * sin(2.0 * PI * freqHz * i / sampleRate)).toInt().toShort()
      }
    }

    val lowFeatures = engine.extractFeatures(synthSine(120.0), sampleRate)
    val highFeatures = engine.extractFeatures(synthSine(290.0), sampleRate)
    assertNotNull(lowFeatures)
    assertNotNull(highFeatures)

    // Silence must return null
    val silence = ShortArray(sampleRate) { 0 }
    assertNull(engine.extractFeatures(silence, sampleRate))

    val profiles = listOf(
      VoiceProfileEntity(
        id = 1L,
        residentId = 10L,
        residentName = "Carlos",
        avgPitchHz = lowFeatures!!.avgPitchHz,
        spectralCentroid = lowFeatures.spectralCentroid,
        rmsEnergy = lowFeatures.rmsEnergy
      ),
      VoiceProfileEntity(
        id = 2L,
        residentId = 20L,
        residentName = "Lucía",
        avgPitchHz = highFeatures!!.avgPitchHz,
        spectralCentroid = highFeatures.spectralCentroid,
        rmsEnergy = highFeatures.rmsEnergy
      )
    )

    val matchLow = engine.identifySpeaker(engine.extractFeatures(synthSine(122.0), sampleRate), profiles)
    assertTrue(matchLow.isKnownSpeaker)
    assertEquals(10L, matchLow.matchedResidentId)

    val matchHigh = engine.identifySpeaker(engine.extractFeatures(synthSine(288.0), sampleRate), profiles)
    assertTrue(matchHigh.isKnownSpeaker)
    assertEquals(20L, matchHigh.matchedResidentId)
  }

  @Test
  fun deviceCapabilityProfiler_inspectsDeviceSafely() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val caps = DeviceCapabilityProfiler.inspect(context)
    assertTrue(caps.totalRamMb >= 512)
    assertTrue(caps.compatibilitySummary.isNotBlank())
  }
}
