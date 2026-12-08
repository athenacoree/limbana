package com.example

import android.app.Application
import com.example.data.db.LibiamaDatabase
import com.example.data.preferences.HubPreferencesRepository
import com.example.data.repository.LibiamaRepository
import com.example.service.AudioKnockMonitor
import com.example.service.AudioLibraryEngine
import com.example.service.BluetoothHubManager
import com.example.service.DeviceCapabilityProfiler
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
    val audioStreamer = LocalCallAudioStreamer(this)
    val callManager = LibiamaCallManager(
      context = this,
      repository = repository,
      wifiMesh = wifiMesh,
      audioEngine = audioEngine,
      audioStreamer = audioStreamer,
      telephony = telephony
    )

    coordinator = LibiamaHubCoordinator(
      context = this,
      repository = repository,
      prefs = prefs,
      capabilities = capabilities,
      security = security,
      knockMonitor = AudioKnockMonitor(this),
      voiceEngine = VoicePhraseEngine(this),
      speakerEngine = SpeakerProfileEngine(this),
      audioEngine = audioEngine,
      wifiMesh = wifiMesh,
      bluetoothManager = BluetoothHubManager(this),
      telephony = telephony,
      callManager = callManager
    )
    coordinator.initialize()
  }
}
