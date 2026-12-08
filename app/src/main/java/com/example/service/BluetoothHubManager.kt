package com.example.service

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.util.UUID

data class BtPeerInfo(
  val name: String,
  val address: String,
  val isPaired: Boolean,
  val rssi: Int = -65
)

class BluetoothHubManager(private val context: Context) {
  companion object {
    val LIBIAMA_SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
  }

  private val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
  private val adapter: BluetoothAdapter? = btManager?.adapter

  private val _isBluetoothEnabled = MutableStateFlow(adapter?.isEnabled == true)
  val isBluetoothEnabled: StateFlow<Boolean> = _isBluetoothEnabled.asStateFlow()

  private val _isDiscovering = MutableStateFlow(false)
  val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

  private val _pairedDevices = MutableStateFlow<List<BtPeerInfo>>(emptyList())
  val pairedDevices: StateFlow<List<BtPeerInfo>> = _pairedDevices.asStateFlow()

  private val _nearbyDiscovered = MutableStateFlow<List<BtPeerInfo>>(emptyList())
  val nearbyDiscovered: StateFlow<List<BtPeerInfo>> = _nearbyDiscovered.asStateFlow()

  private val _incomingBtMessages = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 16)
  val incomingBtMessages: SharedFlow<Pair<String, String>> = _incomingBtMessages.asSharedFlow()

  private val _statusMessage = MutableStateFlow<String?>(null)
  val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

  private var rfcommServerSocket: BluetoothServerSocket? = null
  private var serverJob: Job? = null
  private var receiverRegistered = false

  private val discoveryReceiver = object : BroadcastReceiver() {
    override fun onReceive(ctx: Context?, intent: Intent?) {
      when (intent?.action) {
        BluetoothDevice.ACTION_FOUND -> {
          val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
          } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
          } ?: return
          val rssi = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, (-68).toShort()).toInt()
          val devName = safeDeviceName(device)
          val address = runCatching { device.address }.getOrDefault("")
          if (address.isNotBlank()) {
            val current = _nearbyDiscovered.value.toMutableList()
            current.removeAll { it.address == address }
            current.add(0, BtPeerInfo(name = devName, address = address, isPaired = false, rssi = rssi))
            _nearbyDiscovered.value = current
          }
        }
        BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
          _isDiscovering.value = false
        }
        BluetoothAdapter.ACTION_STATE_CHANGED -> {
          _isBluetoothEnabled.value = adapter?.isEnabled == true
        }
      }
    }
  }

  fun hasConnectPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    } else {
      ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH) == PackageManager.PERMISSION_GRANTED
    }
  }

  fun hasScanPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
    } else {
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
  }

  fun refreshPairedDevices(): List<BtPeerInfo> {
    _isBluetoothEnabled.value = adapter?.isEnabled == true
    val btAdapter = adapter ?: return emptyList()
    if (!hasConnectPermission()) {
      _statusMessage.value = "Permiso Bluetooth requerido para leer dispositivos vinculados."
      return emptyList()
    }
    return try {
      val bonded = btAdapter.bondedDevices.orEmpty().map { dev ->
        BtPeerInfo(
          name = safeDeviceName(dev),
          address = dev.address ?: "",
          isPaired = true,
          rssi = -55
        )
      }.sortedBy { it.name }
      _pairedDevices.value = bonded
      bonded
    } catch (_: SecurityException) {
      _statusMessage.value = "Sin permiso de Bluetooth."
      emptyList()
    }
  }

  fun startDiscovery() {
    val btAdapter = adapter
    if (btAdapter == null || !btAdapter.isEnabled) {
      _statusMessage.value = "Activa el Bluetooth del dispositivo para escanear."
      return
    }
    if (!hasScanPermission() || !hasConnectPermission()) {
      _statusMessage.value = "Permisos de escaneo Bluetooth requeridos."
      return
    }
    registerReceiverIfNeeded()
    try {
      if (btAdapter.isDiscovering) btAdapter.cancelDiscovery()
      val started = btAdapter.startDiscovery()
      _isDiscovering.value = started
      _statusMessage.value = if (started) "Buscando teléfonos y altavoces Bluetooth cercanos..." else "No se pudo iniciar escaneo Bluetooth."
    } catch (_: SecurityException) {
      _isDiscovering.value = false
      _statusMessage.value = "Permiso Bluetooth denegado."
    }
  }

  fun startRfcommServer(scope: CoroutineScope) {
    val btAdapter = adapter ?: return
    if (!btAdapter.isEnabled || !hasConnectPermission() || serverJob?.isActive == true) return
    serverJob = scope.launch(Dispatchers.IO) {
      try {
        val srv = btAdapter.listenUsingRfcommWithServiceRecord("LIBIAMA_HUB", LIBIAMA_SPP_UUID)
        rfcommServerSocket = srv
        while (isActive) {
          val socket = runCatching { srv.accept() }.getOrNull() ?: break
          launch {
            socket.use { s ->
              runCatching {
                val reader = BufferedReader(InputStreamReader(s.inputStream, Charsets.UTF_8))
                val raw = reader.readLine() ?: return@runCatching
                val json = JSONObject(raw)
                val sender = json.optString("sender", safeDeviceName(s.remoteDevice))
                val body = json.optString("body", raw)
                _incomingBtMessages.tryEmit(sender to body)
              }
            }
          }
        }
      } catch (_: SecurityException) {
      } catch (_: Exception) {
      }
    }
  }

  suspend fun sendRfcommMessage(address: String, senderName: String, title: String, body: String): Boolean {
    val btAdapter = adapter ?: return false
    if (!btAdapter.isEnabled || !hasConnectPermission() || address.isBlank()) return false
    return kotlinx.coroutines.withContext(Dispatchers.IO) {
      runCatching {
        val device = btAdapter.getRemoteDevice(address)
        if (hasScanPermission() && btAdapter.isDiscovering) btAdapter.cancelDiscovery()
        device.createRfcommSocketToServiceRecord(LIBIAMA_SPP_UUID).use { socket ->
          socket.connect()
          val json = JSONObject().apply {
            put("sender", senderName)
            put("title", title)
            put("body", body)
            put("timestamp", System.currentTimeMillis())
          }
          val writer = PrintWriter(socket.outputStream, true, Charsets.UTF_8)
          writer.println(json.toString())
          writer.flush()
        }
        true
      }.getOrDefault(false)
    }
  }

  private fun safeDeviceName(device: BluetoothDevice?): String {
    if (device == null) return "Dispositivo BT"
    return try {
      device.name?.takeIf { it.isNotBlank() } ?: device.address ?: "Dispositivo BT"
    } catch (_: SecurityException) {
      "Dispositivo BT"
    }
  }

  private fun registerReceiverIfNeeded() {
    if (receiverRegistered) return
    val filter = IntentFilter().apply {
      addAction(BluetoothDevice.ACTION_FOUND)
      addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
      addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      context.registerReceiver(discoveryReceiver, filter, Context.RECEIVER_EXPORTED)
    } else {
      context.registerReceiver(discoveryReceiver, filter)
    }
    receiverRegistered = true
  }

  fun release() {
    runCatching {
      if (hasScanPermission() && adapter?.isDiscovering == true) adapter.cancelDiscovery()
    }
    runCatching { rfcommServerSocket?.close() }
    serverJob?.cancel()
    if (receiverRegistered) {
      runCatching { context.unregisterReceiver(discoveryReceiver) }
      receiverRegistered = false
    }
  }
}
