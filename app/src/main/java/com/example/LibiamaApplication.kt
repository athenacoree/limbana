package com.example

import android.app.Application
import com.example.data.db.LibiamaDatabase
import com.example.data.preferences.HubPreferencesRepository
import com.example.data.repository.LibiamaRepository
import com.example.service.AudioCaptureCoordinator
import com.example.service.AudioKnockMonitor
import com.example.service.AudioLibraryEngine
import com.example.service.BluetoothHubManager
import com.example.service.BluetoothLePresenceManager
import com.example.service.DeviceCapabilityProfiler
import com.example.service.EmbeddedVoskAsrEngine
import com.example.service.LibiamaCallManager
import com.example.service.LibiamaHubCoordinator
import com.example.service.LocalCallAudioStreamer
import com.example.service.LocalWifiMeshManager
import com.example.service.SecurityAuthManager
import com.example.service.SpeakerProfileEngine
import com.example.service.TelephonySmsController
import com.example.service.VoicePhraseEngine

class LibiamaApplication : Application() {
  lateinit var coordinator: LibiamaHubCoordinator
    private set

  override fun onCreate() {
    super.onCreate()
    val db = LibiamaDatabase.getInstance(this)
    val prefs = HubPreferencesRepository(this)
    val repository = LibiamaRepository(db, prefs)
    val capabilities = DeviceCapabilityProfiler.inspect(this)
    val security = SecurityAuthManager()
    val audioEngine = AudioLibraryEngine(this)
    val wifiMesh = LocalWifiMeshManager(this, security)
    val telephony = TelephonySmsController(this)
    val knockMonitor = AudioKnockMonitor()
    val captureCoordinator = AudioCaptureCoordinator(this, knockMonitor)
    val asrEngine = EmbeddedVoskAsrEngine(this, captureCoordinator)
    val voiceEngine = VoicePhraseEngine(asrEngine)
    val speakerEngine = SpeakerProfileEngine(captureCoordinator)
    val audioStreamer = LocalCallAudioStreamer(this)
    val callManager = LibiamaCallManager(
      context = this,
      repository = repository,
      prefs = prefs,
      wifiMesh = wifiMesh,
      audioEngine = audioEngine,
      audioStreamer = audioStreamer,
      telephony = telephony,
      captureCoordinator = captureCoordinator
    )

    coordinator = LibiamaHubCoordinator(
      context = this,
      repository = repository,
      prefs = prefs,
      capabilities = capabilities,
      security = security,
      knockMonitor = knockMonitor,
      captureCoordinator = captureCoordinator,
      asrEngine = asrEngine,
      voiceEngine = voiceEngine,
      speakerEngine = speakerEngine,
      audioEngine = audioEngine,
      wifiMesh = wifiMesh,
      bluetoothManager = BluetoothHubManager(this),
      blePresence = BluetoothLePresenceManager(this),
      telephony = telephony,
      callManager = callManager
    )
    coordinator.initialize()
  }

  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    if (::coordinator.isInitialized) {
      coordinator.onTrimMemory(level)
    }
  }
}
