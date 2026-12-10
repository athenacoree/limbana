package com.example.service

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelUuid
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class LibiamaBlePeer(
  val address: String,
  val rssi: Int,
  val lastSeenMillis: Long
)

/**
 * BLE discovery/advertising only. A scan result is NOT an authenticated owner
 * and must never be used alone to mark a resident as home.
 */
class BluetoothLePresenceManager(private val context: Context) {
  companion object {
    val SERVICE_UUID: UUID = UUID.fromString("7b9a2f10-6c4d-4a81-9e2b-4c494249414d")
  }

  private val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
  private val adapter: BluetoothAdapter? get() = manager?.adapter
  private val serviceParcelUuid = ParcelUuid(SERVICE_UUID)

  private val _peers = MutableStateFlow<List<LibiamaBlePeer>>(emptyList())
  val peers: StateFlow<List<LibiamaBlePeer>> = _peers.asStateFlow()

  private val _scanning = MutableStateFlow(false)
  val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

  private val _advertising = MutableStateFlow(false)
  val advertising: StateFlow<Boolean> = _advertising.asStateFlow()

  private val _status = MutableStateFlow("Bluetooth BLE sin iniciar")
  val status: StateFlow<String> = _status.asStateFlow()

  private var scanner: BluetoothLeScanner? = null
  private var advertiser: BluetoothLeAdvertiser? = null
  private var scanCallback: ScanCallback? = null
  private var advertiseCallback: AdvertiseCallback? = null

  private fun granted(permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

  private fun hasScanPermission(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) granted(Manifest.permission.BLUETOOTH_SCAN)
    else granted(Manifest.permission.ACCESS_COARSE_LOCATION)

  private fun hasAdvertisePermission(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S || granted(Manifest.permission.BLUETOOTH_ADVERTISE)

  fun start() {
    val bt = adapter
    if (bt == null || !bt.isEnabled) {
      _status.value = "Bluetooth apagado o no disponible"
      return
    }
    startScan(bt)
    startAdvertising(bt)
  }

  private fun startScan(bt: BluetoothAdapter) {
    if (!hasScanPermission()) {
      _status.value = "Falta permiso para detectar dispositivos BLE"
      return
    }
    val bleScanner = bt.bluetoothLeScanner
    if (bleScanner == null) {
      _status.value = "Este teléfono no ofrece escáner BLE"
      return
    }
    if (_scanning.value) return

    val callback = object : ScanCallback() {
      override fun onScanResult(callbackType: Int, result: ScanResult) {
        val address = runCatching { result.device.address }.getOrNull() ?: return
        val updated = _peers.value.filterNot { it.address == address }.toMutableList()
        updated.add(0, LibiamaBlePeer(address, result.rssi, System.currentTimeMillis()))
        _peers.value = updated.take(32)
      }

      override fun onScanFailed(errorCode: Int) {
        _scanning.value = false
        _status.value = "Falló el escaneo BLE (código $errorCode)"
      }
    }

    try {
      bleScanner.startScan(
        listOf(ScanFilter.Builder().setServiceUuid(serviceParcelUuid).build()),
        ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_POWER).build(),
        callback
      )
      scanner = bleScanner
      scanCallback = callback
      _scanning.value = true
      _status.value = "Detectando anuncios LIBIAMA cercanos"
    } catch (_: SecurityException) {
      _status.value = "Android denegó el permiso de escaneo BLE"
    } catch (_: Exception) {
      _status.value = "No se pudo iniciar el escaneo BLE"
    }
  }

  private fun startAdvertising(bt: BluetoothAdapter) {
    if (!hasAdvertisePermission()) {
      _status.value = "Falta permiso para anunciar LIBIAMA por BLE"
      return
    }
    val bleAdvertiser: BluetoothLeAdvertiser? = try { bt.bluetoothLeAdvertiser } catch (_: SecurityException) { null }
    if (bleAdvertiser == null) {
      _status.value = "Este teléfono no admite anuncios BLE"
      return
    }
    if (_advertising.value) return

    val callback = object : AdvertiseCallback() {
      override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
        _advertising.value = true
        _status.value = if (_scanning.value) "LIBIAMA detectando y anunciándose por BLE" else "LIBIAMA anunciándose por BLE"
      }

      override fun onStartFailure(errorCode: Int) {
        _advertising.value = false
        _status.value = "No se pudo anunciar por BLE (código $errorCode)"
      }
    }

    try {
      val settings = AdvertiseSettings.Builder()
        .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
        .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_LOW)
        .setConnectable(false)
        .build()
      val data = AdvertiseData.Builder()
        .setIncludeDeviceName(false)
        .addServiceUuid(serviceParcelUuid)
        .build()
      bleAdvertiser.startAdvertising(settings, data, callback)
      advertiser = bleAdvertiser
      advertiseCallback = callback
    } catch (_: SecurityException) {
      _status.value = "Android denegó el permiso de anuncio BLE"
    } catch (_: Exception) {
      _status.value = "No se pudo iniciar el anuncio BLE"
    }
  }

  fun stop() {
    try {
      if (hasScanPermission()) {
        val cb = scanCallback
        if (cb != null) scanner?.stopScan(cb)
      }
    } catch (_: Exception) {}
    try {
      if (hasAdvertisePermission()) {
        val cb = advertiseCallback
        if (cb != null) advertiser?.stopAdvertising(cb)
      }
    } catch (_: Exception) {}
    scanner = null
    advertiser = null
    scanCallback = null
    advertiseCallback = null
    _scanning.value = false
    _advertising.value = false
    _status.value = "Bluetooth BLE detenido"
  }
}
