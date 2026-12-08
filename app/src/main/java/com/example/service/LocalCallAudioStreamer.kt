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
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.math.abs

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

  private var udpSocket: DatagramSocket? = null
  private var txJob: Job? = null
  private var rxJob: Job? = null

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

  fun startDuplex(
    scope: CoroutineScope,
    localUdpPort: Int,
    remoteIp: String,
    remoteUdpPort: Int
  ) {
    stopDuplex()
    if (remoteIp.isBlank() || remoteUdpPort <= 0) return

    val sampleRate = 8000
    val frameBytes = 320 // 20ms @ 8kHz PCM 16-bit

    _isStreaming.value = true
    setSpeakerphone(_isSpeakerOn.value)

    val socket = runCatching { DatagramSocket(localUdpPort) }.getOrElse { DatagramSocket(0) }
    socket.soTimeout = 1200
    udpSocket = socket

    // Receive & play remote audio frames
    rxJob = scope.launch(Dispatchers.IO) {
      var track: AudioTrack? = null
      try {
        val minPlayBuf = AudioTrack.getMinBufferSize(
          sampleRate,
          AudioFormat.CHANNEL_OUT_MONO,
          AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(frameBytes * 4)

        track = AudioTrack.Builder()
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
          .build()

        track.play()
        val rxBuf = ByteArray(1024)
        while (isActive && _isStreaming.value) {
          val pkt = DatagramPacket(rxBuf, rxBuf.size)
          val ok = runCatching { socket.receive(pkt); true }.getOrDefault(false)
          if (ok && pkt.length > 0) {
            track.write(pkt.data, 0, pkt.length)
            _liveWaveLevel.value = computeLevelFromBytes(pkt.data, pkt.length)
          }
        }
      } catch (_: Exception) {
      } finally {
        runCatching {
          track?.stop()
          track?.release()
        }
      }
    }

    // Capture & send local microphone frames if RECORD_AUDIO granted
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
          recorder.startRecording()

          val targetAddr = InetAddress.getByName(remoteIp)
          val txBuf = ByteArray(frameBytes)
          while (isActive && _isStreaming.value) {
            val read = recorder.read(txBuf, 0, txBuf.size)
            if (read > 0 && !_isMuted.value) {
              val pkt = DatagramPacket(txBuf, read, targetAddr, remoteUdpPort)
              runCatching { socket.send(pkt) }
              val lvl = computeLevelFromBytes(txBuf, read)
              if (lvl > _liveWaveLevel.value) _liveWaveLevel.value = lvl
            }
          }
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        } finally {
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
    txJob = null
    rxJob = null
    runCatching { udpSocket?.close() }
    udpSocket = null
  }
}
