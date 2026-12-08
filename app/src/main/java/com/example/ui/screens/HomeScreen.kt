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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ROUTE_AUDIOS
import com.example.ROUTE_DEVICES
import com.example.ROUTE_RECEPTION
import com.example.ROUTE_SETTINGS
import com.example.data.model.AudioSituation
import com.example.data.model.AvailabilityStatus
import com.example.data.model.HomeMode
import com.example.ui.LibiamaViewModel
import com.example.ui.components.ContextMenuAction
import com.example.ui.components.GelFloatingButton
import com.example.ui.components.GelLivingCore
import com.example.ui.components.GelPanel
import com.example.ui.components.GelSkeletonCard
import com.example.ui.components.LiveWaveformStrip
import com.example.ui.components.OfflineModeChip
import com.example.ui.components.StatusPill
import com.example.ui.components.ThreeDotActionMenu
import com.example.ui.theme.LocalLibiamaColors

/**
 * Pure summary Home Screen (without duplicated full module lists).
 * Shows hub readiness, home mode, live always-on listening & response confirmation, permissions prompt, and quick navigation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
  viewModel: LibiamaViewModel,
  onNavigate: (String) -> Unit,
  onRequestPermissions: () -> Unit = {},
  onOpenAppSettings: () -> Unit = {}
) {
  val ext = LocalLibiamaColors.current
  val isLoading by viewModel.isInitialLoading.collectAsStateWithLifecycle()
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val residents by viewModel.residents.collectAsStateWithLifecycle()
  val devices by viewModel.connectedDevices.collectAsStateWithLifecycle()
  val visitors by viewModel.visitorMessages.collectAsStateWithLifecycle()
  val pending by viewModel.pendingMessages.collectAsStateWithLifecycle()
  val internalNotifications by viewModel.internalNotifications.collectAsStateWithLifecycle()
  val audioClips by viewModel.audioClips.collectAsStateWithLifecycle()
  val hubRunning by viewModel.hubServiceRunning.collectAsStateWithLifecycle()
  val isMonitoring by viewModel.isKnockMonitoring.collectAsStateWithLifecycle()
  val isVadActive by viewModel.isVadActive.collectAsStateWithLifecycle()
  val waveform by viewModel.waveformBars.collectAsStateWithLifecycle()
  val audioLevel by viewModel.audioLevel.collectAsStateWithLifecycle()
  val localIp by viewModel.localIp.collectAsStateWithLifecycle()
  val localPort by viewModel.localPort.collectAsStateWithLifecycle()

  val hasMicPermission by viewModel.hasMicPermission.collectAsStateWithLifecycle()
  val hasNotificationPermission by viewModel.hasNotificationPermission.collectAsStateWithLifecycle()
  val isVoiceListening by viewModel.isVoiceListening.collectAsStateWithLifecycle()
  val listenTotalSeconds by viewModel.listenTotalSeconds.collectAsStateWithLifecycle()
  val listenRemainingSeconds by viewModel.listenRemainingSeconds.collectAsStateWithLifecycle()
  val voiceDetected by viewModel.voiceEnergyDetectedInWindow.collectAsStateWithLifecycle()
  val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
  val voiceStatusNote by viewModel.voiceStatusNote.collectAsStateWithLifecycle()
  val lastResponseConfirmation by viewModel.lastResponseConfirmation.collectAsStateWithLifecycle()

  val availableCount = residents.count { it.availability == AvailabilityStatus.DISPONIBLE }
  val onlineDevicesCount = devices.count { it.isOnline }
  val unreadVisitorsCount = visitors.count { !it.isRead }
  val unreadTrayCount = internalNotifications.count { !it.isRead }
  val latestNotif = internalNotifications.firstOrNull()
  val recordedSituationsCount = AudioSituation.entries
    .filter { it.isSpokenReceptionPrompt }
    .count { sit -> audioClips.any { it.situation == sit && it.isHumanRecording } }
  val totalSpokenSituations = AudioSituation.entries.count { it.isSpokenReceptionPrompt }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    if (isLoading) {
      item { GelSkeletonCard() }
      item { GelSkeletonCard() }
    } else {
      if (!hasMicPermission || !hasNotificationPermission) {
        item {
          GelPanel(accentColor = ext.warningAccent) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.MicOff, contentDescription = null, tint = ext.warningAccent)
              Spacer(modifier = Modifier.width(8.dp))
              Text("Permisos necesarios para escucha automática", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              if (!hasMicPermission) "Falta el permiso de micrófono para escucharte automáticamente al hablar o tocar."
              else "Falta el permiso de notificaciones para avisarte en segundo plano.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(
                onClick = onRequestPermissions,
                modifier = Modifier.weight(1f).height(46.dp).testTag("home_grant_permissions_btn")
              ) {
                Text("Conceder permisos")
              }
              OutlinedButton(
                onClick = onOpenAppSettings,
                modifier = Modifier.height(46.dp)
              ) {
                Text("Ajustes")
              }
            }
          }
        }
      }

      // Live Always-Listening & Response Confirmation Card
      item {
        GelPanel(
          accentColor = when {
            isVoiceListening -> MaterialTheme.colorScheme.primary
            isVadActive -> ext.onlineAccent
            isMonitoring -> ext.onlineAccent
            else -> ext.warningAccent
          }
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(
                imageVector = if (isVoiceListening || isMonitoring) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                contentDescription = null,
                tint = if (isVoiceListening) MaterialTheme.colorScheme.primary else if (isMonitoring) ext.onlineAccent else ext.warningAccent
              )
              Spacer(modifier = Modifier.width(8.dp))
              Column {
                Text(
                  text = when {
                    isVoiceListening -> "Escuchando ahora (${listenRemainingSeconds}s)"
                    isMonitoring -> "Escucha Continua Activa"
                    else -> "Escucha Pausada"
                  },
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold
                )
                Text(
                  text = voiceStatusNote,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
            StatusPill(
              label = when {
                isVoiceListening && (voiceDetected || isVadActive) -> "¡Voz detectada!"
                isVoiceListening -> "Habla (${listenRemainingSeconds}s)"
                isVadActive -> "Voz cerca"
                isMonitoring -> "Siempre ON"
                else -> "Pausado"
              },
              color = if (isVoiceListening || isVadActive) MaterialTheme.colorScheme.primary else if (isMonitoring) ext.onlineAccent else ext.warningAccent
            )
          }

          Spacer(modifier = Modifier.height(8.dp))
          LiveWaveformStrip(bars = waveform, isActive = isMonitoring || isVoiceListening)

          if (isVoiceListening) {
            Spacer(modifier = Modifier.height(8.dp))
            val denom = listenTotalSeconds.coerceAtLeast(1).toFloat()
            LinearProgressIndicator(
              progress = { (listenRemainingSeconds / denom).coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth().height(6.dp)
            )
            if (partialTranscript.isNotBlank()) {
              Spacer(modifier = Modifier.height(6.dp))
              Text(
                text = "Entendiendo: \"$partialTranscript\"",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
              )
            }
          }

          if (!lastResponseConfirmation.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = ext.onlineAccent, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = lastResponseConfirmation!!,
                style = MaterialTheme.typography.labelLarge,
                color = ext.onlineAccent
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GelFloatingButton(
              text = if (isVoiceListening) "Escuchando (${listenRemainingSeconds}s)..." else "Hablar / Escuchar Ahora",
              icon = Icons.Rounded.Mic,
              enabled = hasMicPermission && !isVoiceListening,
              onClick = { viewModel.startManualListeningForEpisode() },
              modifier = Modifier.weight(1f),
              testTag = "home_listen_now_btn"
            )
            if (!isMonitoring && hasMicPermission) {
              OutlinedButton(
                onClick = { viewModel.toggleKnockMonitoring(true) },
                modifier = Modifier.height(48.dp)
              ) {
                Text("Activar")
              }
            }
          }
        }
      }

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
                  ContextMenuAction("Grabar audios de voz ($recordedSituationsCount/$totalSpokenSituations)", Icons.Rounded.Hearing) { onNavigate(ROUTE_AUDIOS) },
                  ContextMenuAction("Gestionar dispositivos", Icons.Rounded.Devices) { onNavigate(ROUTE_DEVICES) },
                  ContextMenuAction("Ajustes del sistema", Icons.Rounded.Settings) { onNavigate(ROUTE_SETTINGS) }
                )
              )
            }
          }

          Spacer(modifier = Modifier.height(6.dp))

          GelLivingCore(
            isActive = hubRunning || isMonitoring || isVoiceListening,
            audioLevel = audioLevel,
            centerIcon = Icons.Rounded.Home,
            headline = settings.nodeName,
            sublabel = "${settings.deviceRole.label} • $localIp:$localPort",
            modifier = Modifier.fillMaxWidth()
          )

          Spacer(modifier = Modifier.height(14.dp))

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

      // Live Home Summary Counters
      item {
        GelPanel {
          Text("Resumen del Hogar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.height(10.dp))

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryMetricTile(
              label = "Micrófono",
              value = if (isMonitoring) "Activo" else "En reposo",
              accent = if (isMonitoring) ext.onlineAccent else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.weight(1f)
            )
            SummaryMetricTile(
              label = "Equipos en red",
              value = "$onlineDevicesCount / ${devices.size}",
              accent = if (onlineDevicesCount > 0) ext.onlineAccent else ext.warningAccent,
              modifier = Modifier.weight(1f)
            )
          }

          Spacer(modifier = Modifier.height(8.dp))

          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SummaryMetricTile(
              label = "Familia disponible",
              value = "$availableCount / ${residents.size}",
              accent = MaterialTheme.colorScheme.primary,
              modifier = Modifier.weight(1f)
            )
            SummaryMetricTile(
              label = "Pendientes / Buzón",
              value = "${unreadVisitorsCount + pending.size + unreadTrayCount}",
              accent = if (unreadVisitorsCount + pending.size + unreadTrayCount > 0) ext.warningAccent else ext.onlineAccent,
              modifier = Modifier.weight(1f)
            )
          }

          Spacer(modifier = Modifier.height(10.dp))
          StatusPill(
            label = if (recordedSituationsCount == totalSpokenSituations) {
              "21/21 situaciones grabadas con voz real"
            } else {
              "Faltan ${totalSpokenSituations - recordedSituationsCount} audios humanos por grabar en Audios"
            },
            color = if (recordedSituationsCount == totalSpokenSituations) ext.onlineAccent else ext.warningAccent
          )

          Spacer(modifier = Modifier.height(14.dp))
          GelFloatingButton(
            text = "Ir a Recepción Inteligente",
            icon = Icons.Rounded.Hearing,
            onClick = { onNavigate(ROUTE_RECEPTION) },
            modifier = Modifier.fillMaxWidth(),
            testTag = "quick_reception_btn"
          )
        }
      }

      // Latest Tray Event Only (full detail lives in Actividad / Bandeja Interna)
      item {
        GelPanel {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Último Aviso en Bandeja Interna", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          }
          Spacer(modifier = Modifier.height(6.dp))
          if (latestNotif == null) {
            Text(
              "Sin avisos recientes. Cada llamada, visita o fallo queda registrado en Bandeja Interna.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          } else {
            Text(latestNotif.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Text(latestNotif.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(4.dp))
            StatusPill(
              label = "${latestNotif.origin.label} • ${latestNotif.deliveryState.label}",
              color = MaterialTheme.colorScheme.secondary
            )
          }
        }
      }
    }
  }
}

@Composable
private fun SummaryMetricTile(
  label: String,
  value: String,
  accent: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier
) {
  GelPanel(modifier = modifier, contentPadding = PaddingValues(12.dp)) {
    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(modifier = Modifier.height(4.dp))
    Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = accent)
  }
}
