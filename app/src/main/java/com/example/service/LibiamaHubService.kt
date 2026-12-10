package com.example.service

import android.Manifest
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.example.LibiamaApplication
import com.example.data.model.DeviceRole
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class LibiamaHubService : Service() {
  companion object {
    const val ACTION_START = "com.example.action.START_HUB"
    const val ACTION_STOP = "com.example.action.STOP_HUB"

    fun start(context: Context): Boolean {
      val intent = Intent(context, LibiamaHubService::class.java).apply { action = ACTION_START }
      return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          context.startForegroundService(intent)
        } else {
          context.startService(intent)
        }
        true
      } catch (_: Exception) {
        false
      }
    }

    fun stop(context: Context) {
      val intent = Intent(context, LibiamaHubService::class.java).apply { action = ACTION_STOP }
      runCatching { context.startService(intent) }
    }
  }

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)\n  private lateinit var blePresence: BluetoothLePresenceManager

  override fun onCreate() {
    super.onCreate()
    NotificationHelper.createChannels(this)
    LibiamaTelecomBridge.ensurePhoneAccountRegistered(this)\n    blePresence = BluetoothLePresenceManager(this)
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val app = applicationContext as LibiamaApplication
    val coordinator = app.coordinator

    if (intent?.action == ACTION_STOP) {
      blePresence.stop()\n      coordinator.captureCoordinator.stopMonitoring()
      coordinator.asrEngine.stopListening()
      coordinator.setHubServiceState(false)
      stopForeground(STOP_FOREGROUND_REMOVE)
      stopSelf()
      return START_NOT_STICKY
    }

    val notification = NotificationHelper.buildHubServiceNotification(
      this,
      "Recepción automática, red LAN/Bluetooth y llamadas internas activas"
    )

    val started = startForegroundCompat(notification)
    if (!started) {
      coordinator.setHubServiceState(false)
      stopSelf()
      return START_NOT_STICKY
    }
    coordinator.setHubServiceState(true)\n    blePresence.start()

    serviceScope.launch {
      val settings = coordinator.prefs.getOnce()
      val token = coordinator.prefs.ensureAuthToken()
      coordinator.knockMonitor.updateSensitivity(settings.knockSensitivity)
      coordinator.knockMonitor.updateCooldownSeconds(settings.knockCooldownSeconds)
      if (settings.knockMonitoringEnabled && coordinator.captureCoordinator.hasRecordPermission()) {
        coordinator.captureCoordinator.startMonitoring(serviceScope)
      }
      coordinator.wifiMesh.startMesh(
        scope = serviceScope,
        nodeName = settings.nodeName,
        isHub = settings.deviceRole == DeviceRole.HUB_J4,
        preferredPort = settings.localPort,
        homeToken = token,
        udpPort = settings.udpAudioPort,
        ramMb = coordinator.capabilities.totalRamMb,
        supportsVosk = DeviceCapabilityProfiler.isVoskModelValidOnDisk(this@LibiamaHubService)
      )
    }

    return START_STICKY
  }

  private fun startForegroundCompat(notification: android.app.Notification): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
      startForeground(NotificationHelper.HUB_NOTIFICATION_ID, notification)
      return true
    }

    val hasRecordAudio = ContextCompat.checkSelfPermission(
      this,
      Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    val hasBtConnect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.BLUETOOTH_CONNECT
      ) == PackageManager.PERMISSION_GRANTED
    } else true

    var fgType = ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
    if (hasRecordAudio) fgType = fgType or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
    if (hasBtConnect && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      fgType = fgType or ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
    }

    return try {
      startForeground(NotificationHelper.HUB_NOTIFICATION_ID, notification, fgType)
      true
    } catch (_: SecurityException) {
      try {
        startForeground(NotificationHelper.HUB_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        true
      } catch (_: SecurityException) {
        false
      }
    }
  }

  override fun onDestroy() {
    val app = applicationContext as? LibiamaApplication
    if (::blePresence.isInitialized) blePresence.stop()\n    app?.coordinator?.captureCoordinator?.stopMonitoring()
    app?.coordinator?.setHubServiceState(false)
    serviceScope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null
}
