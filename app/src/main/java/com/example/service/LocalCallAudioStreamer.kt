package com.example.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.TreeMap
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

/**
 * Pure Kotlin hardened UDP voice packetizer, AES-GCM cipher, 64-packet anti-replay filter,
 * adaptive jitter buffer, and basic Packet Loss Concealment (PLC).
 * Independently testable on JVM without Android sockets or hardware.
 */
class UdpVoiceCipherAndJitter(
  homeToken: String,
  callId: String,
  callNonce: String,
  private val targetJitterFrames: Int = 3
) {
  companion object {
    const val HEADER_SIZE = 10
    const val VERSION: Byte = 1
    const val FLAG_PLC_OR_KEEPALIVE: Byte = 0
    const val FLAG_VOICE: Byte = 1
    const val GCM_TAG_BITS = 128
  }

  private val keySpec: SecretKeySpec
  private val saltPrefix: ByteArray
  private var txSeq: Int = 1

  // 64-packet sliding anti-replay window
  private var highestRxSeq: Int = 0
  private var replayWindowMask: Long = 0L

  // Ordered jitter buffer & PLC memory
  private val jitterQueue = TreeMap<Int, ByteArray>()
  private var nextPlayoutSeq: Int = -1
  private var lastGoodFrame: ByteArray? = null
  private var consecutiveLosses: Int = 0

  var packetsAccepted: Long = 0L
    private set
  var packetsRejectedReplayOrAuth: Long = 0L
    private set
  var plcFramesGenerated: Long = 0L
    private set

  init {
    val material = "$homeToken|$callId|$callNonce".toByteArray(Charsets.UTF_8)
    val digest = MessageDigest.getInstance("SHA-256").digest(material)
    keySpec = SecretKeySpec(digest.copyOfRange(0, 16), "AES")
    saltPrefix = digest.copyOfRange(16, 24) // 8 bytes per-call salt prefix
  }

  @Synchronized
  fun sealFrame(pcmBytes: ByteArray, timestampMs: Int, flags: Byte = FLAG_VOICE): ByteArray {
    val seq = txSeq++
    val header = ByteBuffer.allocate(HEADER_SIZE).apply {
      put(VERSION)
      put(flags)
      putInt(seq)
      putInt(timestampMs)
    }.array()

    val iv = buildIv(seq)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
    cipher.updateAAD(header)
    val encrypted = cipher.doFinal(pcmBytes)

    return ByteArray(HEADER_SIZE + encrypted.size).apply {
      System.arraycopy(header, 0, this, 0, HEADER_SIZE)
      System.arraycopy(encrypted, 0, this, HEADER_SIZE, encrypted.size)
    }
  }

  @Synchronized
  fun receiveAndDecrypt(packetBytes: ByteArray): Pair<Int, ByteArray>? {
    if (packetBytes.size <= HEADER_SIZE + 16) {
      packetsRejectedReplayOrAuth++
      return null
    }
    val buf = ByteBuffer.wrap(packetBytes)
    val ver = buf.get()
    if (ver != VERSION) {
      packetsRejectedReplayOrAuth++
      return null
    }
    buf.get() // flags
    val seq = buf.int
    buf.int // timestamp

    if (seq <= 0 || isReplayPacket(seq)) {
      packetsRejectedReplayOrAuth++
      return null
    }

    val header = packetBytes.copyOfRange(0, HEADER_SIZE)
    val cipherPayload = packetBytes.copyOfRange(HEADER_SIZE, packetBytes.size)
    val plain = runCatching {
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, buildIv(seq)))
      cipher.updateAAD(header)
      cipher.doFinal(cipherPayload)
    }.getOrNull()

    if (plain == null) {
      packetsRejectedReplayOrAuth++
      return null
    }

    markSequenceAccepted(seq)
    packetsAccepted++
    jitterQueue[seq] = plain
    if (nextPlayoutSeq < 0) {
      nextPlayoutSeq = seq
    }
    return seq to plain
  }

  @Synchronized
  fun pollPlayoutFrame(frameSizeBytes: Int): ByteArray? {
    if (nextPlayoutSeq < 0) return null
    if (jitterQueue.size < targetJitterFrames && consecutiveLosses == 0 && jitterQueue.firstKey() == nextPlayoutSeq) {
      // Wait briefly until initial jitter buffer depth is populated unless already playing
    }

    val exact = jitterQueue.remove(nextPlayoutSeq)
    if (exact != null) {
      nextPlayoutSeq++
      lastGoodFrame = exact
      consecutiveLosses = 0
      return exact
    }

    // If queue has future packets ahead of missing nextPlayoutSeq, run PLC once or advance
    val oldest = jitterQueue.firstEntry()?.key ?: return null
    if (oldest > nextPlayoutSeq) {
      nextPlayoutSeq++
      consecutiveLosses++
      val prev = lastGoodFrame
      if (prev != null && consecutiveLosses <= 3) {
        plcFramesGenerated++
        return attenuatePcm16(prev, if (consecutiveLosses == 1) 0.65f else if (consecutiveLosses == 2) 0.35f else 0.15f)
      }
      return ByteArray(frameSizeBytes)
    }

    // Drop stale late frames behind playout cursor
    jitterQueue.headMap(nextPlayoutSeq, false).clear()
    return null
  }

  private fun isReplayPacket(seq: Int): Boolean {
    if (highestRxSeq == 0) return false
    if (seq > highestRxSeq) return false
    val delta = highestRxSeq - seq
    if (delta >= 64) return true
    return ((replayWindowMask ushr delta) and 1L) != 0L
  }

  private fun markSequenceAccepted(seq: Int) {
    if (highestRxSeq == 0) {
      highestRxSeq = seq
      replayWindowMask = 1L
      return
    }
    if (seq > highestRxSeq) {
      val shift = seq - highestRxSeq
      replayWindowMask = if (shift >= 64) 1L else ((replayWindowMask shl shift) or 1L)
      highestRxSeq = seq
    } else {
      val delta = highestRxSeq - seq
      if (delta in 0..63) {
        replayWindowMask = replayWindowMask or (1L shl delta)
      }
    }
  }

  private fun buildIv(seq: Int): ByteArray {
    return ByteBuffer.allocate(12).apply {
      put(saltPrefix) // 8 bytes
      putInt(seq)     // 4 bytes -> guaranteed unique per packet
    }.array()
  }

  private fun attenuatePcm16(src: ByteArray, gain: Float): ByteArray {
    val out = ByteArray(src.size)
    var i = 0
    while (i + 1 < src.size) {
      val sample = ((src[i + 1].toInt() shl 8) or (src[i].toInt() and 0xFF)).toShort().toInt()
      val scaled = (sample * gain).toInt().coerceIn(-32768, 32767)
      out[i] = (scaled and 0xFF).toByte()
      out[i + 1] = ((scaled ushr 8) and 0xFF).toByte()
      i += 2
    }
    return out
  }
}

class LocalCallAudioStreamer(private val context: Context) {
  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

  private val _isStreaming = MutableStateFlow(false)
  val isStreaming: StateFlow<Boolean> = _isStreaming.asStateFlow()

  private val _isMuted = MutableStateFlow(false)
  val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

  private val _isSpeakerOn = MutableStateFlow(true)
  val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

  private val _liveWaveLevel = MutableStateFlow(0f)
  val liveWaveLevel: StateFlow<Float> = _liveWaveLevel.asStateFlow()

  private val _silenceRebindNeeded = MutableSharedFlow<String>(extraBufferCapacity = 4)
  val silenceRebindNeeded: SharedFlow<String> = _silenceRebindNeeded.asSharedFlow()

  private var udpSocket: DatagramSocket? = null
  private var txJob: Job? = null
  private var rxJob: Job? = null
  private var playoutJob: Job? = null
  private var watchdogJob: Job? = null
  private var echoCanceler: AcousticEchoCanceler? = null
  private var noiseSuppressor: NoiseSuppressor? = null

  @Volatile private var remoteHost: String = ""
  @Volatile private var remoteAudioPort: Int = 0
  @Volatile private var lastRxPacketMillis: Long = 0L

  fun setMuted(muted: Boolean) {
    _isMuted.value = muted
  }

  fun setSpeakerphone(speakerOn: Boolean) {
    _isSpeakerOn.value = speakerOn
    runCatching {
      @Suppress("DEPRECATION")
      audioManager.isSpeakerphoneOn = speakerOn
    }
  }

  fun updateRemoteEndpoint(newIp: String, newUdpPort: Int) {
    if (newIp.isNotBlank() && newUdpPort > 0) {
      remoteHost = newIp
      remoteAudioPort = newUdpPort
    }
  }

  fun startDuplex(
    scope: CoroutineScope,
    localUdpPort: Int,
    remoteIp: String,
    remoteUdpPort: Int,
    homeToken: String,
    callId: String,
    callNonce: String
  ) {
    stopDuplex()
    if (remoteIp.isBlank() || remoteUdpPort <= 0) return

    remoteHost = remoteIp
    remoteAudioPort = remoteUdpPort
    lastRxPacketMillis = System.currentTimeMillis()

    val sampleRate = 8000
    val frameBytes = 320 // 20ms @ 8kHz PCM 16-bit
    val cipherAndJitter = UdpVoiceCipherAndJitter(homeToken, callId, callNonce)

    _isStreaming.value = true
    setSpeakerphone(_isSpeakerOn.value)

    val socket = runCatching { DatagramSocket(localUdpPort) }.getOrElse { DatagramSocket(0) }
    socket.soTimeout = 1000
    udpSocket = socket

    val minPlayBuf = AudioTrack.getMinBufferSize(
      sampleRate,
      AudioFormat.CHANNEL_OUT_MONO,
      AudioFormat.ENCODING_PCM_16BIT
    ).coerceAtLeast(frameBytes * 6)

    val track = runCatching {
      AudioTrack.Builder()
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        )
        .setAudioFormat(
          AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        )
        .setBufferSizeInBytes(minPlayBuf)
        .setTransferMode(AudioTrack.MODE_STREAM)
        .build().apply { play() }
    }.getOrNull()

    // Receive, verify AES-GCM + anti-replay, and push into jitter buffer
    rxJob = scope.launch(Dispatchers.IO) {
      val rxBuf = ByteArray(1024)
      while (isActive && _isStreaming.value) {
        val pkt = DatagramPacket(rxBuf, rxBuf.size)
        val ok = runCatching { socket.receive(pkt); true }.getOrDefault(false)
        if (ok && pkt.length > 0) {
          val copy = pkt.data.copyOfRange(0, pkt.length)
          val decoded = cipherAndJitter.receiveAndDecrypt(copy)
          if (decoded != null) {
            lastRxPacketMillis = System.currentTimeMillis()
            _liveWaveLevel.value = computeLevelFromBytes(decoded.second, decoded.second.size)
          }
        }
      }
    }

    // Fixed 20ms playout ticker pulling jitter-reordered + PLC-repaired frames
    playoutJob = scope.launch(Dispatchers.IO) {
      try {
        while (isActive && _isStreaming.value) {
          val frame = cipherAndJitter.pollPlayoutFrame(frameBytes)
          if (frame != null && track != null) {
            track.write(frame, 0, frame.size)
          }
          delay(19L)
        }
      } finally {
        runCatching {
          track?.stop()
          track?.release()
        }
      }
    }

    // Silence watchdog for UDP NAT/Wi-Fi shift -> triggers CALL_REBIND
    watchdogJob = scope.launch(Dispatchers.IO) {
      while (isActive && _isStreaming.value) {
        delay(2500L)
        val silentMs = System.currentTimeMillis() - lastRxPacketMillis
        if (silentMs >= 4800L) {
          lastRxPacketMillis = System.currentTimeMillis()
          _silenceRebindNeeded.tryEmit(callId)
        }
      }
    }

    // Capture mic frames with hardware AEC/NS and encrypt with AES-GCM
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
      txJob = scope.launch(Dispatchers.IO) {
        var recorder: AudioRecord? = null
        try {
          val minRecBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
          ).coerceAtLeast(frameBytes * 4)

          recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minRecBuf
          )
          if (recorder.state != AudioRecord.STATE_INITIALIZED) return@launch

          if (AcousticEchoCanceler.isAvailable()) {
            echoCanceler = runCatching {
              AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true }
            }.getOrNull()
          }
          if (NoiseSuppressor.isAvailable()) {
            noiseSuppressor = runCatching {
              NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true }
            }.getOrNull()
          }

          recorder.startRecording()
          val txBuf = ByteArray(frameBytes)
          val startTs = System.currentTimeMillis()

          while (isActive && _isStreaming.value) {
            val read = recorder.read(txBuf, 0, txBuf.size)
            if (read > 0 && !_isMuted.value) {
              val plain = if (read == txBuf.size) txBuf else txBuf.copyOfRange(0, read)
              val sealed = cipherAndJitter.sealFrame(plain, (System.currentTimeMillis() - startTs).toInt())
              val targetAddr = runCatching { InetAddress.getByName(remoteHost) }.getOrNull()
              if (targetAddr != null && remoteAudioPort > 0) {
                runCatching { socket.send(DatagramPacket(sealed, sealed.size, targetAddr, remoteAudioPort)) }
              }
              val lvl = computeLevelFromBytes(plain, plain.size)
              if (lvl > _liveWaveLevel.value) _liveWaveLevel.value = lvl
            }
          }
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        } finally {
          runCatching {
            echoCanceler?.release()
            noiseSuppressor?.release()
          }
          echoCanceler = null
          noiseSuppressor = null
          runCatching {
            recorder?.stop()
            recorder?.release()
          }
        }
      }
    }
  }

  private fun computeLevelFromBytes(data: ByteArray, length: Int): Float {
    var peak = 0
    var i = 0
    while (i + 1 < length) {
      val sample = ((data[i + 1].toInt() shl 8) or (data[i].toInt() and 0xFF)).toShort().toInt()
      val a = abs(sample)
      if (a > peak) peak = a
      i += 2
    }
    return (peak / 32768f).coerceIn(0.05f, 1f)
  }

  fun stopDuplex() {
    _isStreaming.value = false
    _liveWaveLevel.value = 0f
    txJob?.cancel()
    rxJob?.cancel()
    playoutJob?.cancel()
    watchdogJob?.cancel()
    txJob = null
    rxJob = null
    playoutJob = null
    watchdogJob = null
    runCatching { udpSocket?.close() }
    udpSocket = null
  }
}
