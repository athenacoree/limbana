package com.example.service

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Collections
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class SecurityAuthManager {
  private val seenNonces = Collections.synchronizedSet(LinkedHashSet<String>())
  private val seenSmsFingerprints = Collections.synchronizedSet(LinkedHashSet<String>())
  private val random = SecureRandom()

  fun generateNonce(): String {
    val bytes = ByteArray(12)
    random.nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it) }
  }

  fun signPayload(secret: String, payload: String): String {
    if (secret.isBlank()) return ""
    return runCatching {
      val mac = Mac.getInstance("HmacSHA256")
      mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
      mac.doFinal(payload.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }.getOrDefault("")
  }

  fun verifyLanPacket(
    secret: String,
    payload: String,
    signature: String,
    nonce: String,
    timestampMillis: Long
  ): Boolean {
    if (secret.isBlank()) return true
    if (signature.isBlank() || nonce.isBlank()) return false
    val ageMs = kotlin.math.abs(System.currentTimeMillis() - timestampMillis)
    if (ageMs > 5 * 60_000L) return false
    if (!seenNonces.add(nonce)) return false
    if (seenNonces.size > 400) {
      val iter = seenNonces.iterator()
      if (iter.hasNext()) { iter.next(); iter.remove() }
    }
    val expected = signPayload(secret, payload)
    return MessageDigest.isEqual(
      expected.toByteArray(Charsets.UTF_8),
      signature.toByteArray(Charsets.UTF_8)
    )
  }

  fun isSmsDuplicate(sender: String, body: String): Boolean {
    // Prevent replaying the exact same SMS command from same sender within a 45-second window
    val bucket = System.currentTimeMillis() / 45_000L
    val fp = "${sender.takeLast(8)}|${body.trim()}|$bucket"
    val added = seenSmsFingerprints.add(fp)
    if (seenSmsFingerprints.size > 200) {
      val iter = seenSmsFingerprints.iterator()
      if (iter.hasNext()) { iter.next(); iter.remove() }
    }
    return !added
  }

  fun verifySmsTokenIfRequired(body: String, homeToken: String, requireToken: Boolean): Boolean {
    if (!requireToken || homeToken.isBlank()) return true
    return body.contains(homeToken)
  }
}
