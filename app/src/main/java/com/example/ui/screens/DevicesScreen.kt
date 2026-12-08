package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.ScheduleSend
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.ConnectedDeviceEntity
import com.example.ui.LibiamaViewModel
import com.example.ui.components.ContextMenuAction
import com.example.ui.components.ExpandableGelCard
import com.example.ui.components.GelFloatingButton
import com.example.ui.components.GelPanel
import com.example.ui.components.StatusPill
import com.example.ui.components.ThreeDotActionMenu
import com.example.ui.theme.LocalLibiamaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DevicesScreen(viewModel: LibiamaViewModel) {
  val context = LocalContext.current
  val ext = LocalLibiamaColors.current
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val devices by viewModel.connectedDevices.collectAsStateWithLifecycle()
  val pending by viewModel.pendingMessages.collectAsStateWithLifecycle()
  val caps by viewModel.liveCapabilities.collectAsStateWithLifecycle()
  val localIp by viewModel.localIp.collectAsStateWithLifecycle()
  val localPort by viewModel.localPort.collectAsStateWithLifecycle()
  val wifiRunning by viewModel.isWifiServerRunning.collectAsStateWithLifecycle()
  val wifiScanning by viewModel.isWifiScanning.collectAsStateWithLifecycle()
  val btEnabled by viewModel.isBtEnabled.collectAsStateWithLifecycle()
  val btDiscovering by viewModel.isBtDiscovering.collectAsStateWithLifecycle()
  val pairedBt by viewModel.pairedBtDevices.collectAsStateWithLifecycle()
  val nearbyBt by viewModel.nearbyBtDevices.collectAsStateWithLifecycle()

  var showManualDialog by remember { mutableStateOf(false) }
  var messageTarget by remember { mutableStateOf<ConnectedDeviceEntity?>(null) }
  var manualName by remember { mutableStateOf("") }
  var manualIp by remember { mutableStateOf("192.168.1.") }
  var manualPort by remember { mutableStateOf("48921") }
  var directMessageText by remember { mutableStateOf("") }

  val btPermissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions()
  ) { grants ->
    if (grants.values.any { it }) {
      viewModel.scanBluetoothDevices()
    }
  }

  val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    // 1. Local Node & Network Status Card
    item {
      GelPanel(accentColor = MaterialTheme.colorScheme.primary) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Column {
              Text(settings.nodeName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              Text("TCP $localIp:$localPort • UDP voz ${settings.udpAudioPort}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
          StatusPill(
            label = if (wifiRunning) "Red LAN Activa" else "Iniciando LAN",
            color = if (wifiRunning) ext.onlineAccent else ext.warningAccent
          )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
          "${settings.deviceRole.label} • ${caps.compatibilitySummary}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          StatusPill(
            label = "RAM libre ${caps.availableRamMb}/${caps.totalRamMb} MB",
            color = if (caps.availableRamMb >= 380) ext.onlineAccent else ext.warningAccent
          )
          StatusPill(
            label = if (caps.hasEmbeddedVoskModel) "Vosk listo" else "Modo Ligero",
            color = if (caps.hasEmbeddedVoskModel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
          )
          if (caps.batteryPercent >= 0) {
            StatusPill(
              label = "Bat ${caps.batteryPercent}%${if (caps.isCharging) " ⚡" else ""}",
              color = if (caps.batteryPercent >= 25 || caps.isCharging) ext.onlineAccent else ext.recordAccent
            )
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          GelFloatingButton(
            text = if (wifiScanning) "Buscando Wi-Fi..." else "Buscar Wi-Fi",
            icon = Icons.Rounded.WifiFind,
            onClick = { viewModel.scanWifiPeers() },
            modifier = Modifier.weight(1f),
            testTag = "scan_wifi_btn"
          )
          OutlinedButton(
            onClick = {
              val requiredPerms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
              } else {
                arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION)
              }
              val allGranted = requiredPerms.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
              }
              if (allGranted) viewModel.scanBluetoothDevices()
              else btPermissionLauncher.launch(requiredPerms)
            },
            modifier = Modifier.weight(1f).height(48.dp).testTag("scan_bt_btn")
          ) {
            Icon(Icons.Rounded.BluetoothSearching, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (btDiscovering) "Escaneando..." else "Bluetooth")
          }
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
          onClick = { showManualDialog = true },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_manual_device_btn")
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Vincular Teléfono por IP Manual")
        }
      }
    }

    // 2. Registered Network Devices (One clean card per phone)
    item {
      Text("Teléfonos Registrados (${devices.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }

    if (devices.isEmpty()) {
      item {
        GelPanel {
          Text(
            "Aún no hay teléfonos conectados. Inicia LIBIAMA en tu Xiaomi Redmi A2, Redmi 10A u otro Android en la misma red Wi-Fi y pulsa 'Buscar Wi-Fi' o agrega su IP.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    } else {
      items(devices, key = { it.id }) { dev ->
        GelPanel {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(
              imageVector = if (dev.transport.contains("BT")) Icons.Rounded.Bluetooth else Icons.Rounded.Devices,
              contentDescription = null,
              tint = if (dev.isOnline) ext.onlineAccent else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(dev.deviceName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (dev.isHub) {
                  StatusPill(label = "Centro", color = MaterialTheme.colorScheme.primary)
                }
              }
              Text(
                buildString {
                  append(dev.transport)
                  if (dev.ipAddress.isNotBlank()) append(" • ${dev.ipAddress}:${dev.port}")
                  if (dev.ramMb > 0) append(" • ${dev.ramMb} MB RAM")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
              Spacer(modifier = Modifier.height(6.dp))
              FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill(
                  label = if (dev.isOnline) "En línea" else "Desconectado",
                  color = if (dev.isOnline) ext.onlineAccent else MaterialTheme.colorScheme.onSurfaceVariant
                )
                StatusPill(
                  label = if (dev.isAuthorized) "Autorizado" else "Pendiente",
                  color = if (dev.isAuthorized) MaterialTheme.colorScheme.primary else ext.warningAccent
                )
                if (dev.batteryPercent >= 0) {
                  StatusPill(
                    label = "Bat ${dev.batteryPercent}%${if (dev.isCharging) " ⚡" else ""}",
                    color = if (dev.batteryPercent >= 25 || dev.isCharging) ext.onlineAccent else ext.recordAccent
                  )
                }
                if (dev.supportsVoskOffline) {
                  StatusPill(label = "Vosk Offline", color = MaterialTheme.colorScheme.secondary)
                }
              }
            }
            ThreeDotActionMenu(
              actions = listOf(
                ContextMenuAction(
                  label = if (dev.isAuthorized) "Revocar autorización" else "Autorizar dispositivo",
                  icon = Icons.Rounded.Shield
                ) { viewModel.toggleDeviceAuthorization(dev) },
                ContextMenuAction("Enviar mensaje directo", Icons.Rounded.Send) {
                  messageTarget = dev
                  directMessageText = ""
                },
                ContextMenuAction("Eliminar registro", Icons.Rounded.Delete) { viewModel.deleteDevice(dev.id) }
              )
            )
          }
        }
      }
    }

    // 3. Bluetooth Peers Section
    item {
      ExpandableGelCard(
        title = "Bluetooth del Hogar",
        subtitle = if (btEnabled) "${pairedBt.size} emparejado(s) • ${nearbyBt.size} cercano(s)" else "Adaptador Bluetooth apagado o sin permisos",
        icon = Icons.Rounded.Bluetooth
      ) {
        if (pairedBt.isEmpty() && nearbyBt.isEmpty()) {
          Text("No hay dispositivos Bluetooth visibles o emparejados aún.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
          (pairedBt + nearbyBt).distinctBy { it.address }.forEach { peer ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(peer.name, style = MaterialTheme.typography.labelLarge)
                Text(peer.address, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              StatusPill(
                label = if (peer.isPaired) "Emparejado" else "Detectado",
                color = if (peer.isPaired) ext.onlineAccent else MaterialTheme.colorScheme.secondary
              )
            }
          }
        }
      }
    }

    // 4. Offline Pending Message Queue with retry/expiry visibility
    item {
      ExpandableGelCard(
        title = "Cola de Mensajes Sin Conexión",
        subtitle = "${pending.size} mensaje(s) esperando reconexión",
        icon = Icons.Rounded.ScheduleSend,
        trailingBadge = {
          if (pending.isNotEmpty()) {
            StatusPill(label = "${pending.size}", color = ext.warningAccent)
          }
        }
      ) {
        if (pending.isEmpty()) {
          Text("No hay mensajes pendientes de entrega.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
          pending.forEach { msg ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("Para ${msg.targetDeviceName} (${msg.targetIp})", style = MaterialTheme.typography.labelLarge)
                Text(msg.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                  "${msg.deliveryState.label} • Reintentos: ${msg.retryCount}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.primary
                )
              }
              Text(timeFmt.format(Date(msg.createdAtMillis)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }
      }
    }
  }

  if (showManualDialog) {
    AlertDialog(
      onDismissRequest = { showManualDialog = false },
      title = { Text("Vincular Equipo por IP") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = manualName, onValueChange = { manualName = it }, label = { Text("Nombre (ej: Redmi A2 Cocina)") }, singleLine = true)
          OutlinedTextField(value = manualIp, onValueChange = { manualIp = it }, label = { Text("Dirección IP local") }, singleLine = true)
          OutlinedTextField(value = manualPort, onValueChange = { manualPort = it }, label = { Text("Puerto TCP (48921)") }, singleLine = true)
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.addManualDevice(manualName, manualIp, manualPort.toIntOrNull() ?: 48921)
            manualName = ""
            showManualDialog = false
          },
          enabled = manualName.isNotBlank() && manualIp.isNotBlank()
        ) {
          Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Conectar")
        }
      },
      dismissButton = {
        TextButton(onClick = { showManualDialog = false }) { Text("Cancelar") }
      }
    )
  }

  messageTarget?.let { target ->
    AlertDialog(
      onDismissRequest = { messageTarget = null },
      title = { Text("Enviar a ${target.deviceName}") },
      text = {
        OutlinedTextField(
          value = directMessageText,
          onValueChange = { directMessageText = it },
          label = { Text("Mensaje o comando") },
          placeholder = { Text("Ej: Abre recepción o atiende puerta") }
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.sendMessageToDevice(target, directMessageText)
            messageTarget = null
          },
          enabled = directMessageText.isNotBlank()
        ) {
          Text("Enviar")
        }
      },
      dismissButton = {
        TextButton(onClick = { messageTarget = null }) { Text("Cancelar") }
      }
    )
  }
}
