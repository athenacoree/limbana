package com.example.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.db.AudioClipEntity
import com.example.data.model.AudioOutputRoute
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

class AudioLibraryEngine(private val context: Context) {
  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private val audioDir = File(context.filesDir, "libiama_audio").apply { mkdirs() }
  private val avatarDir = File(context.filesDir, "avatars").apply { mkdirs() }

  private var mediaPlayer: MediaPlayer? = null
  private var mediaRecorder: MediaRecorder? = null
  private var currentRecordingFile: File? = null
  private var recordingStartMillis: Long = 0L

  private val _isRecording = MutableStateFlow(false)
  val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

  private val _isPlaying = MutableStateFlow(false)
  val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

  private val _playingClipTitle = MutableStateFlow<String?>(null)
  val playingClipTitle: StateFlow<String?> = _playingClipTitle.asStateFlow()

  private val _activeRoute = MutableStateFlow(AudioOutputRoute.PHONE_SPEAKER)
  val activeRoute: StateFlow<AudioOutputRoute> = _activeRoute.asStateFlow()

  private val _bluetoothAudioConnected = MutableStateFlow(false)
  val bluetoothAudioConnected: StateFlow<Boolean> = _bluetoothAudioConnected.asStateFlow()

  private val _statusMessage = MutableStateFlow<String?>(null)
  val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

  init {
    refreshBluetoothAudioAvailability()
  }

  fun refreshBluetoothAudioAvailability(): Boolean {
    val hasBt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
      val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
      outputs.any {
        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
          it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
          (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
      }
    } else {
      @Suppress("DEPRECATION")
      audioManager.isBluetoothA2dpOn || audioManager.isBluetoothScoOn
    }
    _bluetoothAudioConnected.value = hasBt
    return hasBt
  }

  fun applyAudioRoute(route: AudioOutputRoute) {
    _activeRoute.value = route
    val btAvailable = refreshBluetoothAudioAvailability()
    try {
      when (route) {
        AudioOutputRoute.BLUETOOTH_SPEAKER -> {
          if (btAvailable) {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
              val btDevice = audioManager.availableCommunicationDevices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                  it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                  it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
              }
              if (btDevice != null) audioManager.setCommunicationDevice(btDevice)
            } else {
              @Suppress("DEPRECATION")
              audioManager.startBluetoothSco()
              @Suppress("DEPRECATION")
              audioManager.isBluetoothScoOn = true
            }
            _statusMessage.value = "Salida de audio: Altavoz Bluetooth"
          } else {
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = true
            _statusMessage.value = "Sin altavoz Bluetooth conectado; usando altavoz del equipo."
          }
        }
        AudioOutputRoute.EARPIECE -> {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.clearCommunicationDevice()
          } else {
            @Suppress("DEPRECATION")
            audioManager.stopBluetoothSco()
            @Suppress("DEPRECATION")
            audioManager.isBluetoothScoOn = false
          }
          @Suppress("DEPRECATION")
          audioManager.isSpeakerphoneOn = false
          _statusMessage.value = "Salida de audio: Auricular"
        }
        AudioOutputRoute.PHONE_SPEAKER -> {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audioManager.clearCommunicationDevice()
          } else {
            @Suppress("DEPRECATION")
            audioManager.stopBluetoothSco()
            @Suppress("DEPRECATION")
            audioManager.isBluetoothScoOn = false
          }
          @Suppress("DEPRECATION")
          audioManager.isSpeakerphoneOn = true
          _statusMessage.value = "Salida de audio: Altavoz del equipo"
        }
      }
    } catch (_: Exception) {
      _statusMessage.value = "Audio en altavoz del dispositivo."
    }
  }

  fun playClip(clip: AudioClipEntity, loop: Boolean = false): Boolean {
    val file = clip.filePath?.let { File(it) }
    if (file != null && file.exists() && file.length() > 0L) {
      return playFile(file.absolutePath, clip.title, loop)
    }
    val rawName = clip.rawResName
    if (!rawName.isNullOrBlank()) {
      return playRawResource(rawName, clip.title, loop)
    }
    _statusMessage.value = "Archivo de audio '${clip.title}' no encontrado; reproduce respaldo."
    return false
  }

  fun playRawResource(rawName: String, displayTitle: String = rawName, loop: Boolean = false): Boolean {
    stopPlayback()
    val resId = context.resources.getIdentifier(rawName, "raw", context.packageName)
    if (resId == 0) {
      _statusMessage.value = "Recurso de audio '$rawName' no disponible."
      return false
    }
    return try {
      val afd = context.resources.openRawResourceFd(resId) ?: return false
      val player = MediaPlayer().apply {
        setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        )
        setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
        afd.close()
        isLooping = loop
        setOnCompletionListener {
          if (!loop) {
            _isPlaying.value = false
            _playingClipTitle.value = null
            it.release()
            if (mediaPlayer === it) mediaPlayer = null
          }
        }
        setOnErrorListener { mp, _, _ ->
          _isPlaying.value = false
          _playingClipTitle.value = null
          mp.release()
          if (mediaPlayer === mp) mediaPlayer = null
          true
        }
        prepare()
        start()
      }
      mediaPlayer = player
      _isPlaying.value = true
      _playingClipTitle.value = displayTitle
      true
    } catch (e: Exception) {
      _isPlaying.value = false
      _playingClipTitle.value = null
      _statusMessage.value = "Error al reproducir audio: ${e.localizedMessage}"
      false
    }
  }

  fun playFile(filePath: String, displayTitle: String = "Audio local", loop: Boolean = false): Boolean {
    stopPlayback()
    val file = File(filePath)
    if (!file.exists() || file.length() == 0L) {
      _statusMessage.value = "Archivo de audio faltante."
      return false
    }
    return try {
      val player = MediaPlayer().apply {
        setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        )
        setDataSource(file.absolutePath)
        isLooping = loop
        setOnCompletionListener {
          if (!loop) {
            _isPlaying.value = false
            _playingClipTitle.value = null
            it.release()
            if (mediaPlayer === it) mediaPlayer = null
          }
        }
        setOnErrorListener { mp, _, _ ->
          _isPlaying.value = false
          _playingClipTitle.value = null
          mp.release()
          if (mediaPlayer === mp) mediaPlayer = null
          true
        }
        prepare()
        start()
      }
      mediaPlayer = player
      _isPlaying.value = true
      _playingClipTitle.value = displayTitle
      true
    } catch (e: Exception) {
      _isPlaying.value = false
      _playingClipTitle.value = null
      _statusMessage.value = "No se pudo reproducir: ${e.localizedMessage}"
      false
    }
  }

  fun stopPlayback() {
    runCatching {
      mediaPlayer?.stop()
      mediaPlayer?.release()
    }
    mediaPlayer = null
    _isPlaying.value = false
    _playingClipTitle.value = null
  }

  fun startRecording(prefix: String = "clip"): Boolean {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
      _statusMessage.value = "Permiso de micrófono requerido para grabar."
      return false
    }
    stopRecording()
    val outFile = File(audioDir, "${prefix}_${System.currentTimeMillis()}.m4a")
    return try {
      val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        MediaRecorder(context)
      } else {
        @Suppress("DEPRECATION")
        MediaRecorder()
      }
      recorder.apply {
        setAudioSource(MediaRecorder.AudioSource.MIC)
        setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        setAudioEncodingBitRate(96000)
        setAudioSamplingRate(22050)
        setOutputFile(outFile.absolutePath)
        prepare()
        start()
      }
      mediaRecorder = recorder
      currentRecordingFile = outFile
      recordingStartMillis = System.currentTimeMillis()
      _isRecording.value = true
      true
    } catch (e: Exception) {
      _statusMessage.value = "No se pudo iniciar grabación: ${e.localizedMessage}"
      runCatching { outFile.delete() }
      false
    }
  }

  fun stopRecording(): Pair<String, Int>? {
    if (!_isRecording.value) return null
    val file = currentRecordingFile
    val elapsedSec = ((System.currentTimeMillis() - recordingStartMillis) / 1000L).toInt().coerceAtLeast(1)
    runCatching {
      mediaRecorder?.stop()
      mediaRecorder?.release()
    }
    mediaRecorder = null
    currentRecordingFile = null
    _isRecording.value = false
    return if (file != null && file.exists() && file.length() > 0L) {
      file.absolutePath to elapsedSec
    } else {
      null
    }
  }

  suspend fun importAudioFromUri(uri: Uri): Pair<String, Int>? = withContext(Dispatchers.IO) {
    runCatching {
      val ext = context.contentResolver.getType(uri)?.substringAfterLast("/")?.take(5) ?: "m4a"
      val outFile = File(audioDir, "imp_${System.currentTimeMillis()}.$ext")
      context.contentResolver.openInputStream(uri)?.use { input ->
        outFile.outputStream().use { output -> input.copyTo(output) }
      }
      if (!outFile.exists() || outFile.length() == 0L) return@withContext null
      val durationSec = runCatching {
        val mp = MediaPlayer()
        mp.setDataSource(outFile.absolutePath)
        mp.prepare()
        val sec = (mp.duration / 1000).coerceAtLeast(1)
        mp.release()
        sec
      }.getOrDefault(3)
      outFile.absolutePath to durationSec
    }.getOrNull()
  }

  suspend fun importAvatarFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
      val outFile = File(avatarDir, "avatar_${System.currentTimeMillis()}.jpg")
      context.contentResolver.openInputStream(uri)?.use { input ->
        outFile.outputStream().use { output -> input.copyTo(output) }
      }
      if (outFile.exists() && outFile.length() > 0L) outFile.absolutePath else null
    }.getOrNull()
  }

  fun saveIncomingAudioBytes(bytes: ByteArray, prefix: String = "intercom"): String? {
    return try {
      val outFile = File(audioDir, "${prefix}_${System.currentTimeMillis()}.m4a")
      outFile.writeBytes(bytes)
      outFile.absolutePath
    } catch (_: Exception) {
      null
    }
  }

  fun release() {
    stopPlayback()
    stopRecording()
  }
}
