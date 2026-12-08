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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ROUTE_COMMS
import com.example.ROUTE_DEVICES
import com.example.ROUTE_RECEPTION
import com.example.data.model.EventCategory
import com.example.data.model.EventSeverity
import com.example.data.model.NotificationOrigin
import com.example.data.model.NotificationPriority
import com.example.ui.LibiamaViewModel
import com.example.ui.components.ContextMenuAction
import com.example.ui.components.ExpandableGelCard
import com.example.ui.components.GelPanel
import com.example.ui.components.StatusPill
import com.example.ui.components.ThreeDotActionMenu
import com.example.ui.theme.LocalLibiamaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ActivityScreen(
  viewModel: LibiamaViewModel,
  onNavigate: (String) -> Unit = {}
) {
  val ext = LocalLibiamaColors.current
  val internalNotifications by viewModel.internalNotifications.collectAsStateWithLifecycle()
  val eventLogs by viewModel.eventLogs.collectAsStateWithLifecycle()
  val reminders by viewModel.reminders.collectAsStateWithLifecycle()
  val audioClips by viewModel.audioClips.collectAsStateWithLifecycle()

  var selectedCategory by remember { mutableStateOf<EventCategory?>(null) }
  var selectedSeverity by remember { mutableStateOf<EventSeverity?>(null) }
  var searchQuery by remember { mutableStateOf("") }
  var showReminderDialog by remember { mutableStateOf(false) }

  var remTitle by remember { mutableStateOf("") }
  var remDetail by remember { mutableStateOf("") }
  var remHour by remember { mutableStateOf("21") }
  var remMin by remember { mutableStateOf("00") }
  var remClipId by remember { mutableStateOf<Long?>(null) }

  val filteredLogs = remember(eventLogs, selectedCategory, selectedSeverity, searchQuery) {
    eventLogs.filter { log ->
      val catOk = selectedCategory == null || log.category == selectedCategory
      val sevOk = selectedSeverity == null || log.severity == selectedSeverity
      val q = searchQuery.trim().lowercase()
      val queryOk = q.isEmpty() || log.title.lowercase().contains(q) || log.detail.lowercase().contains(q)
      catOk && sevOk && queryOk
    }
  }

  val unreadTrayCount = remember(internalNotifications) { internalNotifications.count { !it.isRead } }
  val timeFmt = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    // 1. Persistent Internal Notification Tray (Survives Android permission denials & muted channels)
    item {
      GelPanel(accentColor = if (unreadTrayCount > 0) MaterialTheme.colorScheme.primary else null) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Column {
              Text("Bandeja Interna Persistente", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              Text(
                "$unreadTrayCount sin leer • Conserva avisos aunque Android bloquee notificaciones",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
          if (internalNotifications.isNotEmpty()) {
            ThreeDotActionMenu(
              actions = listOf(
                ContextMenuAction("Vaciar bandeja interna", Icons.Rounded.Delete) {
                  viewModel.clearInternalNotifications()
                }
              )
            )
          }
        }

        if (internalNotifications.isEmpty()) {
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            "No hay avisos en la bandeja interna.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        } else {
          Spacer(modifier = Modifier.height(10.dp))
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            internalNotifications.take(12).forEach { item ->
              val prioColor = when (item.priority) {
                NotificationPriority.URGENTE -> ext.recordAccent
                NotificationPriority.ALTA -> ext.warningAccent
                NotificationPriority.NORMAL -> MaterialTheme.colorScheme.primary
                NotificationPriority.BAJA -> MaterialTheme.colorScheme.secondary
              }
              GelPanel(
                accentColor = if (!item.isRead) prioColor else null,
                contentPadding = PaddingValues(12.dp)
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(label = item.origin.label, color = prioColor)
                    StatusPill(label = item.deliveryState.label, color = MaterialTheme.colorScheme.secondary)
                    if (item.androidBlockedOrMuted) {
                      StatusPill(label = "Solo app", color = ext.warningAccent)
                    }
                  }
                  Text(timeFmt.format(Date(item.createdAtMillis)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(item.sensitiveBody.ifBlank { item.body }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  val targetRoute = when (item.origin) {
                    NotificationOrigin.RECEPCION -> ROUTE_RECEPTION
                    NotificationOrigin.LLAMADA -> ROUTE_COMMS
                    NotificationOrigin.WIFI, NotificationOrigin.BLUETOOTH -> ROUTE_DEVICES
                    else -> null
                  }
                  if (targetRoute != null) {
                    OutlinedButton(
                      onClick = {
                        viewModel.markInternalNotificationRead(item.id)
                        onNavigate(targetRoute)
                      },
                      modifier = Modifier.height(38.dp)
                    ) {
                      Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                      Spacer(Modifier.width(4.dp))
                      Text("Abrir")
                    }
                  }
                  if (!item.isRead) {
                    OutlinedButton(
                      onClick = { viewModel.markInternalNotificationRead(item.id) },
                      modifier = Modifier.height(38.dp)
                    ) {
                      Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(15.dp))
                      Spacer(Modifier.width(4.dp))
                      Text("Leído")
                    }
                  }
                  if (!item.isHandled) {
                    Button(
                      onClick = { viewModel.markInternalNotificationHandled(item.id) },
                      modifier = Modifier.height(38.dp)
                    ) {
                      Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                      Spacer(Modifier.width(4.dp))
                      Text("Atendido")
                    }
                  }
                }
              }
            }
          }
        }
      }
    }

    // 2. Scheduled Reminders Expandable Card
    item {
      ExpandableGelCard(
        title = "Recordatorios Programados",
        subtitle = "${reminders.count { it.isActive }} activo(s) de ${reminders.size}",
        icon = Icons.Rounded.Alarm,
        trailingBadge = {
          if (reminders.isNotEmpty()) {
            StatusPill(label = "${reminders.size}", color = MaterialTheme.colorScheme.primary)
          }
        }
      ) {
        OutlinedButton(
          onClick = { showReminderDialog = true },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_reminder_btn")
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Nuevo Recordatorio")
        }

        if (reminders.isEmpty()) {
          Spacer(modifier = Modifier.height(8.dp))
          Text("Sin recordatorios configurados.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
          Spacer(modifier = Modifier.height(8.dp))
          reminders.forEach { rem ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("${String.format("%02d:%02d", rem.hour, rem.minute)} • ${rem.title}", style = MaterialTheme.typography.labelLarge)
                Text(rem.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              Switch(checked = rem.isActive, onCheckedChange = { viewModel.toggleReminder(rem, it) })
              IconButton(onClick = { viewModel.deleteReminder(rem.id) }) {
                Icon(Icons.Rounded.Delete, contentDescription = "Eliminar recordatorio")
              }
            }
          }
        }
      }
    }

    // 3. Collapsible Filters + Unified Event Log
    item {
      ExpandableGelCard(
        title = "Filtros del Historial (${filteredLogs.size})",
        subtitle = if (selectedCategory == null && selectedSeverity == null && searchQuery.isBlank()) "Todos los acontecimientos" else "Filtro activo",
        icon = Icons.Rounded.History
      ) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          label = { Text("Buscar en actividad o errores") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          FilterChip(
            selected = selectedSeverity == null,
            onClick = { selectedSeverity = null },
            label = { Text("Todos niveles") }
          )
          EventSeverity.entries.forEach { sev ->
            FilterChip(
              selected = selectedSeverity == sev,
              onClick = { selectedSeverity = if (selectedSeverity == sev) null else sev },
              label = { Text(sev.label) }
            )
          }
        }

        Spacer(modifier = Modifier.height(4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          FilterChip(
            selected = selectedCategory == null,
            onClick = { selectedCategory = null },
            label = { Text("Todas áreas") }
          )
          EventCategory.entries.forEach { cat ->
            FilterChip(
              selected = selectedCategory == cat,
              onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
              label = { Text(cat.label) }
            )
          }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = {
              selectedCategory = null
              selectedSeverity = null
              searchQuery = ""
            },
            modifier = Modifier.weight(1f)
          ) { Text("Limpiar filtros") }
          OutlinedButton(
            onClick = { viewModel.clearAllLogs() },
            modifier = Modifier.weight(1f)
          ) { Text("Vaciar historial") }
        }
      }
    }

    if (filteredLogs.isEmpty()) {
      item {
        GelPanel {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.NotificationsOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.width(8.dp))
            Text("No hay acontecimientos registrados para los filtros seleccionados.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    } else {
      items(filteredLogs, key = { it.id }) { log ->
        val sevColor = when (log.severity) {
          EventSeverity.INFO -> MaterialTheme.colorScheme.primary
          EventSeverity.ALERTA -> ext.warningAccent
          EventSeverity.ERROR -> ext.recordAccent
          EventSeverity.SEGURIDAD -> ext.gradientEnd
        }
        GelPanel(contentPadding = PaddingValues(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              StatusPill(label = log.category.label, color = MaterialTheme.colorScheme.secondary)
              StatusPill(label = log.severity.label, color = sevColor)
            }
            Text(timeFmt.format(Date(log.timestampMillis)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(log.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
          Text(log.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    }
  }

  if (showReminderDialog) {
    AlertDialog(
      onDismissRequest = { showReminderDialog = false },
      title = { Text("Nuevo Recordatorio") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = remTitle, onValueChange = { remTitle = it }, label = { Text("Título") }, singleLine = true)
          OutlinedTextField(value = remDetail, onValueChange = { remDetail = it }, label = { Text("Detalle") }, singleLine = true)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = remHour, onValueChange = { remHour = it }, label = { Text("Hora (0-23)") }, modifier = Modifier.weight(1f), singleLine = true)
            OutlinedTextField(value = remMin, onValueChange = { remMin = it }, label = { Text("Min (0-59)") }, modifier = Modifier.weight(1f), singleLine = true)
          }
          Text("Audio humano opcional al sonar:", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            audioClips.filter { it.isHumanRecording }.take(4).forEach { clip ->
              FilterChip(
                selected = remClipId == clip.id,
                onClick = { remClipId = if (remClipId == clip.id) null else clip.id },
                label = { Text(clip.title) }
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.saveReminder(
              title = remTitle,
              detail = remDetail,
              hour = remHour.toIntOrNull() ?: 21,
              minute = remMin.toIntOrNull() ?: 0,
              targetDevice = "Todos los dispositivos",
              clipId = remClipId
            )
            remTitle = ""
            remDetail = ""
            showReminderDialog = false
          },
          enabled = remTitle.isNotBlank()
        ) {
          Text("Guardar")
        }
      },
      dismissButton = {
        TextButton(onClick = { showReminderDialog = false }) { Text("Cancelar") }
      }
    )
  }
}
