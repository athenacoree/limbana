package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Doorbell
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AvailabilityStatus
import com.example.data.model.DeviceRole
import com.example.data.model.HomeMode
import com.example.ui.LibiamaViewModel
import com.example.ui.components.ContextMenuAction
import com.example.ui.components.ExpandableGelCard
import com.example.ui.components.GelFloatingButton
import com.example.ui.components.GelLivingCore
import com.example.ui.components.GelPanel
import com.example.ui.components.GelSkeletonCard
import com.example.ui.components.OfflineModeChip
import com.example.ui.components.ResidentAvatar
import com.example.ui.components.StatusPill
import com.example.ui.components.ThreeDotActionMenu
import com.example.ui.theme.LocalLibiamaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
  viewModel: LibiamaViewModel,
  onNavigate: (String) -> Unit
) {
  val ext = LocalLibiamaColors.current
  val isLoading by viewModel.isInitialLoading.collectAsStateWithLifecycle()
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val residents by viewModel.residents.collectAsStateWithLifecycle()
  val devices by viewModel.connectedDevices.collectAsStateWithLifecycle()
  val visitors by viewModel.visitorMessages.collectAsStateWithLifecycle()
  val pending by viewModel.pendingMessages.collectAsStateWithLifecycle()
  val hubRunning by viewModel.hubServiceRunning.collectAsStateWithLifecycle()
  val isMonitoring by viewModel.isKnockMonitoring.collectAsStateWithLifecycle()
  val audioLevel by viewModel.audioLevel.collectAsStateWithLifecycle()
  val localIp by viewModel.localIp.collectAsStateWithLifecycle()
  val localPort by viewModel.localPort.collectAsStateWithLifecycle()

  val availablePeople = residents.filter { it.availability == AvailabilityStatus.DISPONIBLE }
  val onlineDevices = devices.filter { it.isOnline }
  val unreadVisitors = visitors.filter { !it.isRead }
  val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    if (isLoading) {
      item { GelSkeletonCard() }
      item { GelSkeletonCard() }
    } else {
      // Hero Frosted Gel Living Core Card
      item {
        GelPanel {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            OfflineModeChip()
            Row(verticalAlignment = Alignment.CenterVertically) {
              StatusPill(
                label = if (hubRunning) "2do Plano Activo" else "Primer Plano",
                color = if (hubRunning) ext.onlineAccent else MaterialTheme.colorScheme.primary
              )
              ThreeDotActionMenu(
                actions = listOf(
                  ContextMenuAction("Abrir Recepción", Icons.Rounded.Doorbell) { onNavigate("reception") },
                  ContextMenuAction("Gestionar Dispositivos", Icons.Rounded.Devices) { onNavigate("devices") },
                  ContextMenuAction("Configuración General", Icons.Rounded.Settings) { onNavigate("settings") }
                )
              )
            }
          }

          Spacer(modifier = Modifier.height(6.dp))

          GelLivingCore(
            isActive = hubRunning || isMonitoring,
            audioLevel = audioLevel,
            centerIcon = Icons.Rounded.Home,
            headline = settings.nodeName,
            sublabel = "${settings.deviceRole.label} • $localIp:$localPort",
            modifier = Modifier.fillMaxWidth()
          )

          Spacer(modifier = Modifier.height(14.dp))

          // Home Mode Selector Pills
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            HomeMode.entries.forEach { mode ->
              FilterChip(
                selected = settings.homeMode == mode,
                onClick = { viewModel.setHomeMode(mode) },
                label = { Text(mode.label) },
                modifier = Modifier.padding(horizontal = 3.dp).testTag("home_mode_${mode.name.lowercase()}")
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Servicio Persistente en Segundo Plano", style = MaterialTheme.typography.titleMedium)
              Text(
                if (hubRunning) "Escucha, red LAN y recordatorios activos incluso con pantalla apagada"
                else "Actívalo para mantener el centro operativo continuamente",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            Switch(
              checked = hubRunning,
              onCheckedChange = { viewModel.toggleHubForegroundService(it) },
              modifier = Modifier.testTag("home_fgs_switch")
            )
          }
        }
      }

      // Quick Access Actions
      item {
        GelPanel {
          Text("Accesos Rápidos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GelFloatingButton(
              text = "Recepción",
              icon = Icons.Rounded.Hearing,
              onClick = { onNavigate("reception") },
              modifier = Modifier.weight(1f),
              testTag = "quick_reception_btn"
            )
            GelFloatingButton(
              text = "Llamadas",
              icon = Icons.Rounded.Call,
              onClick = { onNavigate("communication") },
              modifier = Modifier.weight(1f),
              testTag = "quick_comms_btn"
            )
          }
          Spacer(modifier = Modifier.height(8.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            AssistChip(
              onClick = { onNavigate("personas") },
              leadingIcon = { Icon(Icons.Rounded.Group, contentDescription = null, modifier = Modifier.size(16.dp)) },
              label = { Text("Personas") }
            )
            AssistChip(
              onClick = { onNavigate("audios") },
              leadingIcon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp)) },
              label = { Text("Audios") }
            )
            AssistChip(
              onClick = { onNavigate("automations") },
              leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
              label = { Text("Reglas") }
            )
            AssistChip(
              onClick = { onNavigate("devices") },
              leadingIcon = { Icon(Icons.Rounded.Devices, contentDescription = null, modifier = Modifier.size(16.dp)) },
              label = { Text("Dispositivos") }
            )
          }
        }
      }

      // Expandable Floating Card: Connected Devices & Center Status
      item {
        ExpandableGelCard(
          title = "Centro y Dispositivos Conectados",
          subtitle = "${onlineDevices.size} en línea de ${devices.size} registrados • ${viewModel.capabilities.compatibilitySummary}",
          icon = Icons.Rounded.Devices,
          trailingBadge = {
            StatusPill(
              label = "${onlineDevices.size} activos",
              color = if (onlineDevices.isNotEmpty()) ext.onlineAccent else ext.warningAccent
            )
          }
        ) {
          if (devices.isEmpty()) {
            Text("Aún no hay teléfonos vinculados. Abre Dispositivos para descubrir equipos por Wi-Fi local o Bluetooth.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = { onNavigate("devices") }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
              Text("Buscar Teléfonos Cercanos")
            }
          } else {
            devices.take(4).forEach { dev ->
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(dev.deviceName, style = MaterialTheme.typography.labelLarge)
                  Text("${dev.transport} • ${dev.ipAddress.ifBlank { dev.bluetoothAddress }}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(
                  label = if (dev.isOnline) "En línea" else "Desconectado",
                  color = if (dev.isOnline) ext.onlineAccent else MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
          }
        }
      }

      // Expandable Floating Card: Available People
      item {
        ExpandableGelCard(
          title = "Personas Disponibles",
          subtitle = "${availablePeople.size} disponible(s) de ${residents.size} integrante(s)",
          icon = Icons.Rounded.Group,
          trailingBadge = {
            StatusPill(label = "${availablePeople.size}/${residents.size}", color = MaterialTheme.colorScheme.primary)
          }
        ) {
          if (residents.isEmpty()) {
            Text("No hay integrantes registrados todavía. Agrega familiares para habilitar horarios, llamadas y recepción.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = { onNavigate("personas") }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
              Text("Registrar Integrante")
            }
          } else {
            residents.forEach { res ->
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                ResidentAvatar(name = res.name, photoPath = res.photoPath, size = 36.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(res.name, style = MaterialTheme.typography.labelLarge)
                  Text("${res.roleLabel} • ${res.availability.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(
                  onClick = { viewModel.startInternalCall(res, "Inicio", "Llamada directa desde panel") },
                  modifier = Modifier.height(40.dp)
                ) {
                  Text("Llamar")
                }
              }
            }
          }
        }
      }

      // Expandable Floating Card: Recent Visits & Pending Messages
      item {
        ExpandableGelCard(
          title = "Visitas y Mensajes Pendientes",
          subtitle = "${unreadVisitors.size} visita(s) sin leer • ${pending.size} aviso(s) en cola",
          icon = Icons.Rounded.MarkEmailUnread,
          trailingBadge = {
            if (unreadVisitors.isNotEmpty() || pending.isNotEmpty()) {
              StatusPill(label = "${unreadVisitors.size + pending.size} pend.", color = ext.warningAccent)
            }
          }
        ) {
          if (visitors.isEmpty() && pending.isEmpty()) {
            Text("Buzón de visitas y cola de envíos al día.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          } else {
            visitors.take(3).forEach { v ->
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("${v.visitorName} -> ${v.requestedResidentName}", style = MaterialTheme.typography.labelLarge)
                  Text(v.noteText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(timeFmt.format(Date(v.timestampMillis)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
            if (pending.isNotEmpty()) {
              Spacer(modifier = Modifier.height(6.dp))
              Text("En cola de entrega para equipos desconectados: ${pending.size}", style = MaterialTheme.typography.labelMedium, color = ext.warningAccent)
            }
          }
        }
      }

      // Reception State Card
      item {
        ExpandableGelCard(
          title = "Estado del Sistema de Recepción",
          subtitle = if (isMonitoring) "Micrófono detectando golpes y sonidos" else "Micrófono en espera",
          icon = Icons.Rounded.Shield
        ) {
          Text(
            "Perfil de hardware: ${viewModel.capabilities.manufacturer} ${viewModel.capabilities.model} (Android ${viewModel.capabilities.androidVersion}, ${viewModel.capabilities.totalRamMb} MB RAM)",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedButton(
            onClick = { onNavigate("reception") },
            modifier = Modifier.fillMaxWidth().height(48.dp)
          ) {
            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Ir a Recepción Inteligente")
          }
        }
      }
    }
  }
}
