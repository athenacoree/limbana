package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Doorbell
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.model.AudioSituation
import com.example.data.model.AvailabilityStatus
import com.example.ui.LibiamaViewModel
import com.example.ui.components.ContextMenuAction
import com.example.ui.components.ExpandableGelCard
import com.example.ui.components.GelFloatingButton
import com.example.ui.components.GelPanel
import com.example.ui.components.LiveWaveformStrip
import com.example.ui.components.StatusPill
import com.example.ui.components.ThreeDotActionMenu
import com.example.ui.theme.LocalLibiamaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReceptionScreen(viewModel: LibiamaViewModel) {
  val context = LocalContext.current
  val ext = LocalLibiamaColors.current
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val isMonitoring by viewModel.isKnockMonitoring.collectAsStateWithLifecycle()
  val waveform by viewModel.waveformBars.collectAsStateWithLifecycle()
  val knockError by viewModel.knockError.collectAsStateWithLifecycle()
  val isVoiceListening by viewModel.isVoiceListening.collectAsStateWithLifecycle()
  val voiceStatus by viewModel.voiceStatusNote.collectAsStateWithLifecycle()
  val lastMatch by viewModel.lastPhraseMatch.collectAsStateWithLifecycle()
  val lastSpeaker by viewModel.lastSpeakerMatch.collectAsStateWithLifecycle()
  val isEnrollingVoice by viewModel.isEnrollingVoice.collectAsStateWithLifecycle()
  val phrases by viewModel.phraseTriggers.collectAsStateWithLifecycle()
  val residents by viewModel.residents.collectAsStateWithLifecycle()
  val messages by viewModel.visitorMessages.collectAsStateWithLifecycle()
  val isRecording by viewModel.isRecordingAudio.collectAsStateWithLifecycle()

  var visitorName by remember { mutableStateOf("") }
  var selectedResidentId by remember { mutableStateOf<Long?>(null) }
  var reasonText by remember { mutableStateOf("") }
  var commandInput by remember { mutableStateOf("") }
  var consentChecked by remember { mutableStateOf(false) }
  var recordedAudioPath by remember { mutableStateOf<String?>(null) }
  var recordedDuration by remember { mutableIntStateOf(0) }
  var showAddPhraseDialog by remember { mutableStateOf(false) }
  var pendingMicAction by remember { mutableStateOf<String?>(null) }

  val micLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) {
      when (pendingMicAction) {
        "knock" -> viewModel.toggleKnockMonitoring(true)
        "voice" -> viewModel.startVoiceRecognitionCapture()
        "speaker" -> viewModel.verifySpeakerSample()
        "visitor_rec" -> viewModel.startAudioRecording("visitor")
      }
    }
    pendingMicAction = null
  }

  fun runWithMic(action: String, block: () -> Unit) {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
      block()
    } else {
      pendingMicAction = action
      micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
  }

  val selectedResident = residents.firstOrNull { it.id == selectedResidentId } ?: residents.firstOrNull()
  val dateFmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    // Acoustic Knock & Sound Reception Monitor
    item {
      GelPanel {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.Hearing, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Column {
              Text("Recepción Acústica", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              Text(
                if (isMonitoring) "Micrófono escuchando golpes o llamados" else "Micrófono en reposo visible",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
          GelFloatingButton(
            text = if (isMonitoring) "Pausar" else "Activar",
            icon = if (isMonitoring) Icons.Rounded.MicOff else Icons.Rounded.Mic,
            onClick = {
              if (isMonitoring) viewModel.toggleKnockMonitoring(false)
              else runWithMic("knock") { viewModel.toggleKnockMonitoring(true) }
            },
            testTag = "reception_knock_toggle_btn"
          )
        }

        Spacer(modifier = Modifier.height(12.dp))
        LiveWaveformStrip(bars = waveform, isActive = isMonitoring)

        if (!knockError.isNullOrBlank()) {
          Spacer(modifier = Modifier.height(6.dp))
          Text(knockError!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("Sensibilidad ante golpes", style = MaterialTheme.typography.labelMedium)
          Text("${(settings.knockSensitivity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
          value = settings.knockSensitivity,
          onValueChange = { viewModel.setKnockSensitivity(it) },
          valueRange = 0.15f..1.0f
        )
      }
    }

    // Separate Speech Recognition & Speaker Identification Card
    item {
      ExpandableGelCard(
        title = "Reconocimiento de Voz y Hablante",
        subtitle = voiceStatus,
        icon = Icons.Rounded.RecordVoiceOver,
        initiallyExpanded = true,
        trailingBadge = {
          ThreeDotActionMenu(
            actions = listOf(
              ContextMenuAction("Agregar frase clave", Icons.Rounded.Add) { showAddPhraseDialog = true }
            )
          )
        }
      ) {
        Text(
          "Palabras e intenciones se procesan por separado del perfil acústico del hablante (nunca como prueba única de identidad).",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          GelFloatingButton(
            text = if (isVoiceListening) "Escuchando..." else "Reconocer Palabras",
            icon = Icons.Rounded.Mic,
            onClick = { runWithMic("voice") { viewModel.startVoiceRecognitionCapture() } },
            modifier = Modifier.weight(1f),
            testTag = "reception_voice_btn"
          )
          OutlinedButton(
            onClick = { runWithMic("speaker") { viewModel.verifySpeakerSample() } },
            enabled = !isEnrollingVoice,
            modifier = Modifier.weight(1f).height(48.dp).testTag("verify_speaker_btn")
          ) {
            Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isEnrollingVoice) "Analizando..." else "Evaluar Voz")
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(
            value = commandInput,
            onValueChange = { commandInput = it },
            placeholder = { Text("Ej: Vengo a entregar un paquete") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          Button(
            onClick = {
              viewModel.processTextCommand(commandInput)
              commandInput = ""
            },
            enabled = commandInput.isNotBlank(),
            modifier = Modifier.height(48.dp)
          ) { Text("Interpretar") }
        }

        lastMatch?.let { m ->
          Spacer(modifier = Modifier.height(8.dp))
          StatusPill(
            label = "Intención: ${m.detectedIntent}" + (m.matchedResident?.let { " • ${it.name}" } ?: ""),
            color = MaterialTheme.colorScheme.primary
          )
        }
        lastSpeaker?.let { sp ->
          Spacer(modifier = Modifier.height(6.dp))
          StatusPill(
            label = sp.advisoryNote,
            color = if (sp.isKnownSpeaker) ext.onlineAccent else ext.warningAccent
          )
        }

        if (phrases.isNotEmpty()) {
          Spacer(modifier = Modifier.height(10.dp))
          Text("Frases configuradas:", style = MaterialTheme.typography.labelLarge)
          phrases.forEach { p ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("\"${p.phrase}\"", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text("${p.intentGroup} • ${p.situation.label}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              Switch(checked = p.isEnabled, onCheckedChange = { viewModel.togglePhraseTrigger(p, it) })
              IconButton(onClick = { viewModel.deletePhraseTrigger(p.id) }) {
                Icon(Icons.Rounded.Delete, contentDescription = "Eliminar frase")
              }
            }
          }
        }
      }
    }

    // Visitor Reception Desk (Privacy-preserving: no exact family location exposed!)
    item {
      GelPanel(accentColor = MaterialTheme.colorScheme.primary) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Rounded.Doorbell, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(modifier = Modifier.width(8.dp))
          Column {
            Text("Atención al Visitante", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Solo muestra disponibilidad general, sin revelar ubicación exacta.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
          value = visitorName,
          onValueChange = { visitorName = it },
          label = { Text("Nombre del visitante") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("reception_visitor_name")
        )

        Spacer(modifier = Modifier.height(8.dp))
        if (residents.isEmpty()) {
          Text("Registra personas en el módulo Personas para habilitar llamadas desde recepción.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            residents.forEach { res ->
              val availableLabel = if (res.availability == AvailabilityStatus.DISPONIBLE) "Disponible" else "No disponible ahora"
              FilterChip(
                selected = selectedResident?.id == res.id,
                onClick = { selectedResidentId = res.id },
                label = { Text("${res.name.substringBefore(" ")} ($availableLabel)") }
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = reasonText,
          onValueChange = { reasonText = it },
          label = { Text("Motivo de la visita o mensaje") },
          modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(checked = consentChecked, onCheckedChange = { consentChecked = it })
          Text(
            "Aviso de grabación: el visitante autoriza guardar mensaje de audio en el buzón local.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
          )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          GelFloatingButton(
            text = "Llamada Interna",
            icon = Icons.Rounded.Call,
            enabled = selectedResident != null,
            onClick = {
              selectedResident?.let {
                viewModel.startInternalCall(it, visitorName.ifBlank { "Visitante" }, reasonText.ifBlank { "En puerta principal" })
              }
            },
            modifier = Modifier.weight(1f),
            testTag = "reception_internal_call_btn"
          )
          OutlinedButton(
            onClick = {
              if (isRecording) {
                val res = viewModel.stopRecordingForVisitor()
                if (res != null) {
                  recordedAudioPath = res.first
                  recordedDuration = res.second
                }
              } else {
                if (!consentChecked) {
                  viewModel.submitVisitorMessage(visitorName, selectedResident?.name ?: "Hogar", reasonText, null, 0, false)
                } else {
                  runWithMic("visitor_rec") { viewModel.startAudioRecording("visitor") }
                }
              }
            },
            enabled = consentChecked || isRecording,
            modifier = Modifier.weight(1f).height(48.dp)
          ) {
            Icon(if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isRecording) "Detener" else "Grabar Voz")
          }
        }

        if (recordedAudioPath != null) {
          Spacer(modifier = Modifier.height(6.dp))
          StatusPill(label = "Audio listo (${recordedDuration}s)", color = ext.onlineAccent)
        }

        Spacer(modifier = Modifier.height(8.dp))
        Button(
          onClick = {
            viewModel.submitVisitorMessage(
              visitorName = visitorName,
              residentName = selectedResident?.name ?: "Hogar",
              note = reasonText,
              audioPath = recordedAudioPath,
              durationSec = recordedDuration,
              consentGiven = consentChecked
            )
            visitorName = ""
            reasonText = ""
            recordedAudioPath = null
            recordedDuration = 0
            consentChecked = false
          },
          modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
          Text("Guardar en Buzón de Visitas")
        }
      }
    }

    // Visitor Mailbox List
    item {
      Text("Buzón de Visitas (${messages.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }

    items(messages, key = { it.id }) { msg ->
      GelPanel(contentPadding = PaddingValues(14.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
              imageVector = if (msg.isRead) Icons.Rounded.DoneAll else Icons.Rounded.MarkEmailUnread,
              contentDescription = null,
              tint = if (msg.isRead) ext.onlineAccent else MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
              Text(msg.visitorName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
              Text("Para ${msg.requestedResidentName} • ${dateFmt.format(Date(msg.timestampMillis))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
          ThreeDotActionMenu(
            actions = listOf(
              ContextMenuAction("Marcar como leído", Icons.Rounded.DoneAll) { viewModel.markVisitorRead(msg.id) },
              ContextMenuAction("Eliminar", Icons.Rounded.Delete) { viewModel.deleteVisitorMessage(msg.id) }
            )
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(msg.noteText, style = MaterialTheme.typography.bodySmall)
        if (!msg.audioFilePath.isNullOrBlank()) {
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedButton(
            onClick = {
              viewModel.playAudioFile(msg.audioFilePath)
              viewModel.markVisitorRead(msg.id)
            },
            modifier = Modifier.height(44.dp)
          ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Reproducir mensaje (${msg.durationSeconds}s)")
          }
        }
      }
    }
  }

  if (showAddPhraseDialog) {
    var phrase by remember { mutableStateOf("") }
    var intentGroup by remember { mutableStateOf("SOLICITUD_VISITA") }
    var selectedSit by remember { mutableStateOf(AudioSituation.BIENVENIDA_VISITA) }
    AlertDialog(
      onDismissRequest = { showAddPhraseDialog = false },
      title = { Text("Nueva Frase de Recepción") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = phrase, onValueChange = { phrase = it }, label = { Text("Frase o palabra clave") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = intentGroup, onValueChange = { intentGroup = it }, label = { Text("Intención") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AudioSituation.entries.take(5).forEach { sit ->
              FilterChip(selected = selectedSit == sit, onClick = { selectedSit = sit }, label = { Text(sit.label) })
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.addPhraseTrigger(phrase, intentGroup, null, selectedSit)
            showAddPhraseDialog = false
          },
          enabled = phrase.isNotBlank()
        ) { Text("Guardar") }
      },
      dismissButton = { TextButton(onClick = { showAddPhraseDialog = false }) { Text("Cancelar") } }
    )
  }
}
