package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.SpeakerPhone
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AudioOutputRoute
import com.example.data.model.InternalCallState
import com.example.service.ActiveInternalCall
import com.example.ui.LibiamaViewModel
import com.example.ui.components.ContextMenuAction
import com.example.ui.components.GelFloatingButton
import com.example.ui.components.GelPanel
import com.example.ui.components.ResidentAvatar
import com.example.ui.components.StatusPill
import com.example.ui.components.ThreeDotActionMenu
import com.example.ui.theme.LocalLibiamaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CommunicationScreen(viewModel: LibiamaViewModel) {
  val context = LocalContext.current
  val ext = LocalLibiamaColors.current
  val residents by viewModel.residents.collectAsStateWithLifecycle()
  val callRecords by viewModel.callRecords.collectAsStateWithLifecycle()
  val activeRoute by viewModel.activeAudioRoute.collectAsStateWithLifecycle()
  val btConnected by viewModel.btAudioConnected.collectAsStateWithLifecycle()
  val isIntercomTx by viewModel.isIntercomTransmitting.collectAsStateWithLifecycle()

  var messageInput by remember { mutableStateOf("") }
  var reasonInput by remember { mutableStateOf("") }

  val micLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) viewModel.toggleVoluntaryIntercom()
  }

  val timeFmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    // Initiate Internal LIBIAMA Call
    item {
      GelPanel(accentColor = MaterialTheme.colorScheme.primary) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.PhoneInTalk, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Column {
              Text("Llamadas Internas LIBIAMA", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              Text("Señalización LAN / respaldo SMS y voz en directo por Wi-Fi local", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
          ThreeDotActionMenu(
            actions = listOf(
              ContextMenuAction("Limpiar historial de llamadas", Icons.Rounded.Delete) { viewModel.clearCallHistory() }
            )
          )
        }

        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
          value = reasonInput,
          onValueChange = { reasonInput = it },
          label = { Text("Motivo (opcional)") },
          placeholder = { Text("Ej: Visita en puerta principal") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))
        if (residents.isEmpty()) {
          Text("Registra integrantes con sus dispositivos en Personas para realizar llamadas internas.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
          residents.forEach { res ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              ResidentAvatar(name = res.name, photoPath = res.photoPath, size = 40.dp)
              Spacer(modifier = Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(res.name, style = MaterialTheme.typography.labelLarge)
                Text(
                  "${res.linkedDeviceName.ifBlank { "Sin equipo asignado" }} • ${res.commPreference.label}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
              GelFloatingButton(
                text = "Llamar",
                icon = Icons.Rounded.Call,
                onClick = {
                  viewModel.startInternalCall(res, "Centro LIBIAMA", reasonInput.ifBlank { "Comunicación interna" })
                },
                testTag = "internal_call_res_${res.id}"
              )
            }
          }
        }
      }
    }

    // Audio Output & Voluntary Voice Note Broadcast
    item {
      GelPanel {
        Text("Canal de Audio y Mensajería Interna", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          AudioOutputRoute.entries.forEach { route ->
            FilterChip(
              selected = activeRoute == route,
              onClick = { viewModel.setAudioOutputRoute(route) },
              leadingIcon = {
                Icon(
                  imageVector = if (route == AudioOutputRoute.BLUETOOTH_SPEAKER) Icons.Rounded.BluetoothAudio else Icons.Rounded.SpeakerPhone,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp)
                )
              },
              label = { Text(route.label) }
            )
          }
        }
        if (btConnected) {
          Spacer(modifier = Modifier.height(4.dp))
          StatusPill(label = "Altavoz Bluetooth enlazado", color = ext.onlineAccent)
        }

        Spacer(modifier = Modifier.height(10.dp))
        GelFloatingButton(
          text = if (isIntercomTx) "Detener y Enviar Nota de Voz" else "Enviar Nota de Voz Voluntaria",
          icon = if (isIntercomTx) Icons.Rounded.Stop else Icons.Rounded.Campaign,
          onClick = {
            val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (ok || isIntercomTx) viewModel.toggleVoluntaryIntercom()
            else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
          },
          modifier = Modifier.fillMaxWidth(),
          testTag = "comms_ptt_btn"
        )

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(
            value = messageInput,
            onValueChange = { messageInput = it },
            placeholder = { Text("Mensaje a todos los teléfonos conectados") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          Button(
            onClick = {
              viewModel.broadcastMessageToAll("Mensaje Interno LIBIAMA", messageInput)
              messageInput = ""
            },
            enabled = messageInput.isNotBlank(),
            modifier = Modifier.height(48.dp)
          ) {
            Icon(Icons.Rounded.Send, contentDescription = "Enviar mensaje")
          }
        }
      }
    }

    // Internal Call History
    item {
      Text("Registro de Llamadas Internas (${callRecords.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }

    if (callRecords.isEmpty()) {
      item {
        GelPanel {
          Text("No se han realizado llamadas internas aún.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    } else {
      items(callRecords, key = { it.id }) { rec ->
        GelPanel(contentPadding = PaddingValues(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("${rec.visitorName} -> ${rec.requestedResidentName}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
              Text("${rec.reason} • ${rec.targetDeviceName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
              StatusPill(
                label = rec.finalState.label,
                color = when (rec.finalState) {
                  InternalCallState.CONECTADA, InternalCallState.FINALIZADA -> ext.onlineAccent
                  InternalCallState.RECHAZADA, InternalCallState.DISPOSITIVO_DESCONECTADO -> ext.recordAccent
                  else -> ext.warningAccent
                }
              )
              Spacer(modifier = Modifier.height(4.dp))
              Text("${rec.durationSeconds}s • ${timeFmt.format(Date(rec.timestampMillis))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InternalCallOverlay(
  call: ActiveInternalCall,
  isMuted: Boolean,
  isSpeaker: Boolean,
  waveLevel: Float,
  viewModel: LibiamaViewModel
) {
  val ext = LocalLibiamaColors.current
  val clips by viewModel.audioClips.collectAsStateWithLifecycle()
  val infinite = rememberInfiniteTransition(label = "call_wave")
  val pulse by infinite.animateFloat(
    initialValue = 0.85f,
    targetValue = 1.25f,
    animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
    label = "ring_pulse"
  )

  val isTerminal = call.state == InternalCallState.FINALIZADA ||
    call.state == InternalCallState.RECHAZADA ||
    call.state == InternalCallState.SIN_RESPUESTA ||
    call.state == InternalCallState.DISPOSITIVO_DESCONECTADO

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          listOf(
            Color(0xFF070C1A).copy(alpha = 0.96f),
            Color(0xFF101C3A).copy(alpha = 0.97f),
            Color(0xFF070C1A).copy(alpha = 0.98f)
          )
        )
      )
      .padding(24.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        StatusPill(label = "Llamada Interna LIBIAMA", color = ext.gradientStart)
        if (isTerminal) {
          IconButton(onClick = { viewModel.dismissCallOverlay() }) {
            Icon(Icons.Rounded.Close, contentDescription = "Cerrar pantalla", tint = Color.White)
          }
        }
      }

      Spacer(modifier = Modifier.height(6.dp))

      // Contact Avatar + Audio Wave Animation
      Box(contentAlignment = Alignment.Center, modifier = Modifier.size(164.dp)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val c = Offset(size.width / 2f, size.height / 2f)
          val r = (size.minDimension / 2f) * (0.68f + waveLevel * 0.25f) * pulse
          drawCircle(
            color = ext.gradientStart.copy(alpha = 0.24f),
            radius = r,
            center = c
          )
          drawCircle(
            color = ext.gradientEnd.copy(alpha = 0.16f),
            radius = r * 1.18f,
            center = c
          )
        }
        ResidentAvatar(name = call.requestedResidentName, photoPath = call.residentPhotoPath, size = 96.dp)
      }

      Text(call.requestedResidentName, style = MaterialTheme.typography.headlineMedium, color = Color.White, fontWeight = FontWeight.Bold)
      Text("Visitante: ${call.visitorName}", style = MaterialTheme.typography.titleMedium, color = Color(0xFFBAE6FD))
      Text(call.reason, style = MaterialTheme.typography.bodyMedium, color = Color(0xFF94A3B8))

      StatusPill(
        label = if (call.state == InternalCallState.CONECTADA) {
          "${call.state.label} • ${String.format("%02d:%02d", call.elapsedSeconds / 60, call.elapsedSeconds % 60)}"
        } else {
          call.state.label
        },
        color = when (call.state) {
          InternalCallState.CONECTADA -> ext.onlineAccent
          InternalCallState.RECHAZADA, InternalCallState.DISPOSITIVO_DESCONECTADO -> ext.recordAccent
          else -> ext.gradientStart
        }
      )

      // Play associated pre-recorded audio during call
      if (clips.isNotEmpty() && !isTerminal) {
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = Color.White.copy(alpha = 0.08f)
        ) {
          Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Reproducir audio en llamada", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              clips.take(3).forEach { clip ->
                OutlinedButton(
                  onClick = { viewModel.playClipDuringCall(clip) },
                  modifier = Modifier.height(36.dp),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                  Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text(clip.title, maxLines = 1, style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
              }
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      // Call Controls
      if (call.isIncoming && call.state == InternalCallState.LLAMANDO) {
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
          Button(
            onClick = { viewModel.rejectIncomingCall() },
            colors = ButtonDefaults.buttonColors(containerColor = ext.recordAccent),
            shape = CircleShape,
            modifier = Modifier.size(70.dp).testTag("call_reject_btn")
          ) {
            Icon(Icons.Rounded.CallEnd, contentDescription = "Rechazar", tint = Color.White, modifier = Modifier.size(30.dp))
          }
          Button(
            onClick = { viewModel.acceptIncomingCall() },
            colors = ButtonDefaults.buttonColors(containerColor = ext.onlineAccent),
            shape = CircleShape,
            modifier = Modifier.size(70.dp).testTag("call_accept_btn")
          ) {
            Icon(Icons.Rounded.Call, contentDescription = "Aceptar", tint = Color.White, modifier = Modifier.size(30.dp))
          }
        }
      } else if (!isTerminal) {
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = { viewModel.toggleCallMute() },
            modifier = Modifier
              .size(56.dp)
              .clip(CircleShape)
              .background(if (isMuted) ext.warningAccent else Color.White.copy(alpha = 0.14f))
              .testTag("call_mute_btn")
          ) {
            Icon(if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic, contentDescription = "Silenciar", tint = Color.White)
          }
          Button(
            onClick = { viewModel.endInternalCall() },
            colors = ButtonDefaults.buttonColors(containerColor = ext.recordAccent),
            shape = CircleShape,
            modifier = Modifier.size(68.dp).testTag("call_end_btn")
          ) {
            Icon(Icons.Rounded.CallEnd, contentDescription = "Finalizar llamada", tint = Color.White, modifier = Modifier.size(28.dp))
          }
          IconButton(
            onClick = { viewModel.toggleCallSpeaker() },
            modifier = Modifier
              .size(56.dp)
              .clip(CircleShape)
              .background(if (isSpeaker) ext.gradientStart.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.14f))
              .testTag("call_speaker_btn")
          ) {
            Icon(Icons.Rounded.VolumeUp, contentDescription = "Altavoz", tint = Color.White)
          }
        }
      } else {
        Button(
          onClick = { viewModel.dismissCallOverlay() },
          modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
          Text("Cerrar Pantalla de Llamada")
        }
      }
    }
  }
}
