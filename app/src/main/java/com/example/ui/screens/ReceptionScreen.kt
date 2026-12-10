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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Doorbell
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.MarkEmailUnread
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import com.example.ROUTE_AUDIOS
import com.example.data.model.AudioSituation
import com.example.data.model.ReceptionEpisodeState
import com.example.service.IntentEntityParser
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
fun ReceptionScreen(
  viewModel: LibiamaViewModel,
  onNavigate: (String) -> Unit,
  onRequestPermissions: () -> Unit = {},
  onOpenAppSettings: () -> Unit = {}
) {
  val context = LocalContext.current
  val ext = LocalLibiamaColors.current
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val isMonitoring by viewModel.isKnockMonitoring.collectAsStateWithLifecycle()
  val isVadActive by viewModel.isVadActive.collectAsStateWithLifecycle()
  val waveform by viewModel.waveformBars.collectAsStateWithLifecycle()
  val knockError by viewModel.knockError.collectAsStateWithLifecycle()

  val currentEpisode by viewModel.currentEpisode.collectAsStateWithLifecycle()
  val episodeTurns by viewModel.activeEpisodeTurns.collectAsStateWithLifecycle()
  val awaitingConsentId by viewModel.awaitingAudioConsentEpisodeId.collectAsStateWithLifecycle()
  val missingHumanSit by viewModel.missingHumanSituation.collectAsStateWithLifecycle()
  val lastResponseConfirmation by viewModel.lastResponseConfirmation.collectAsStateWithLifecycle()

  val hasMicPermission by viewModel.hasMicPermission.collectAsStateWithLifecycle()
  val isVoiceListening by viewModel.isVoiceListening.collectAsStateWithLifecycle()
  val voiceDetectedInWindow by viewModel.voiceEnergyDetectedInWindow.collectAsStateWithLifecycle()
  val partialText by viewModel.partialTranscript.collectAsStateWithLifecycle()
  val residents by viewModel.residents.collectAsStateWithLifecycle()
  val messages by viewModel.visitorMessages.collectAsStateWithLifecycle()
  val isRecording by viewModel.isRecordingAudio.collectAsStateWithLifecycle()

  var showManualEntryDialog by remember { mutableStateOf(false) }
  var showAdvancedAudioSettings by remember { mutableStateOf(false) }
  var showConversationSimulator by remember { mutableStateOf(false) }
  var simulatorDraft by remember { mutableStateOf("Hola, buenas") }
  var simulatorHistory by remember { mutableStateOf(emptyList<String>()) }
  var consentChecked by remember { mutableStateOf(false) }
  var recordedAudioPath by remember { mutableStateOf<String?>(null) }
  var recordedDuration by remember { mutableIntStateOf(0) }
  var pendingMicAction by remember { mutableStateOf<String?>(null) }

  val micLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission()
  ) { granted ->
    viewModel.onPermissionsUpdated(allowForegroundServiceStart = true)
    if (granted) {
      when (pendingMicAction) {
        "knock" -> viewModel.toggleKnockMonitoring(true)
        "voice" -> viewModel.startManualListeningForEpisode()
        "consent_rec" -> viewModel.startAudioRecording("visitor_consent")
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

  val dateFmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    if (!hasMicPermission) {
      item {
        GelPanel(accentColor = ext.warningAccent) {
          Text("Permiso de micrófono requerido", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            "Para que LIBIAMA escuche automáticamente tu voz y los golpes de puerta, concede el permiso de micrófono.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onRequestPermissions, modifier = Modifier.weight(1f).height(46.dp)) {
              Text("Conceder ahora")
            }
            OutlinedButton(onClick = onOpenAppSettings, modifier = Modifier.height(46.dp)) {
              Text("Ajustes")
            }
          }
        }
      }
    }

    // 1. Acoustic Knock & VAD Reception Monitor
    item {
      GelPanel(
        accentColor = when {
          isVoiceListening -> MaterialTheme.colorScheme.primary
          isVadActive -> ext.onlineAccent
          else -> null
        }
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.Hearing, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Column {
              Text("Recepción Automática", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              Text(
                when {
                  isVoiceListening -> "Escuchando conversación… puedes hablar con naturalidad"
                  isMonitoring -> "Escucha continua activa (habla o toca la puerta)"
                  else -> "Micrófono en reposo"
                },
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

        Spacer(modifier = Modifier.height(10.dp))
        LiveWaveformStrip(bars = waveform, isActive = isMonitoring || isVoiceListening)

        if (!knockError.isNullOrBlank()) {
          Spacer(modifier = Modifier.height(6.dp))
          Text(knockError!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
          "Detecta golpes y saludos, responde con audios y espera a que la persona termine de hablar.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(onClick = { showAdvancedAudioSettings = !showAdvancedAudioSettings }) {
          Text(if (showAdvancedAudioSettings) "Ocultar ajustes de detección" else "Ajustar detección de golpes")
        }
        if (showAdvancedAudioSettings) {
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Sensibilidad", style = MaterialTheme.typography.labelMedium)
            Text("${(settings.knockSensitivity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
          }
          Slider(
            value = settings.knockSensitivity,
            onValueChange = { viewModel.setKnockSensitivity(it) },
            valueRange = 0.15f..1.0f
          )
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          StatusPill(
            label = when {
              isVoiceListening -> "Conversación activa"
              isMonitoring -> "Recepción preparada"
              else -> "Recepción pausada"
            },
            color = MaterialTheme.colorScheme.secondary
          )
          if (isVadActive || voiceDetectedInWindow) {
            StatusPill(label = "¡Voz detectada!", color = ext.onlineAccent)
          }
        }
        if (partialText.isNotBlank()) {
          Spacer(modifier = Modifier.height(6.dp))
          Text("Captando: \"$partialText\"", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        if (!lastResponseConfirmation.isNullOrBlank()) {
          Spacer(modifier = Modifier.height(6.dp))
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = ext.onlineAccent, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(lastResponseConfirmation!!, style = MaterialTheme.typography.labelLarge, color = ext.onlineAccent)
          }
        }
      }
    }

    // Prompt if a spoken human audio was missing when an episode needed it (never substitutes tones/TTS)
    missingHumanSit?.let { sit ->
      item {
        GelPanel(accentColor = ext.warningAccent) {
          Text("Falta audio humano para: ${sit.label}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = ext.warningAccent)
          Spacer(modifier = Modifier.height(4.dp))
          Text("Frase sugerida: \"${sit.suggestedScript}\"", style = MaterialTheme.typography.bodySmall)
          Spacer(modifier = Modifier.height(8.dp))
          OutlinedButton(onClick = { onNavigate(ROUTE_AUDIOS) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Grabar ahora en Audios")
          }
        }
      }
    }

    // 2. Live Auto-Updating VisitEpisode Card (Zero Manual Input Required)
    item {
      GelPanel(accentColor = MaterialTheme.colorScheme.primary) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Doorbell, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Episodio de Visita en Curso", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          }
          ThreeDotActionMenu(
            actions = listOf(
              ContextMenuAction("Escuchar petición ahora", Icons.Rounded.RecordVoiceOver) {
                runWithMic("voice") { viewModel.startManualListeningForEpisode() }
              },
              ContextMenuAction("Registrar recado manual", Icons.Rounded.Add) {
                showManualEntryDialog = true
              },
              ContextMenuAction("Simular conversación", Icons.Rounded.PlayArrow) {
                showConversationSimulator = true
              }
            )
          )
        }

        Spacer(modifier = Modifier.height(8.dp))
        val ep = currentEpisode
        if (ep == null) {
          Text(
            "Esperando voz o toque en puerta. LIBIAMA detecta la visita automáticamente, abre su tiempo de espera para escucharte, responde y notifica al hogar.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Spacer(modifier = Modifier.height(10.dp))
          GelFloatingButton(
            text = if (isVoiceListening) "Escuchando conversación…" else "Atender visita",
            icon = Icons.Rounded.Mic,
            enabled = !isVoiceListening,
            onClick = { runWithMic("voice") { viewModel.startManualListeningForEpisode() } },
            modifier = Modifier.fillMaxWidth(),
            testTag = "reception_voice_btn"
          )
        } else {
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            StatusPill(
              label = ep.state.label,
              color = when (ep.state) {
                ReceptionEpisodeState.VISIT_COMPLETED, ReceptionEpisodeState.MESSAGE_SAVED -> ext.onlineAccent
                ReceptionEpisodeState.NEEDS_ATTENTION -> ext.warningAccent
                else -> MaterialTheme.colorScheme.primary
              }
            )
            StatusPill(label = ep.detectedIntent.label, color = MaterialTheme.colorScheme.secondary)
            StatusPill(label = "Aviso: ${ep.residentNotifyState.label}", color = MaterialTheme.colorScheme.tertiary)
          }

          Spacer(modifier = Modifier.height(10.dp))
          Text("Visitante: ${ep.visitorName} (${ep.visitorNameSource})", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
          Text("Para: ${ep.requestedResidentName}", style = MaterialTheme.typography.bodySmall)
          Text("Motivo: ${ep.reasonSummary}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          if (ep.playedClipTitle.isNotBlank()) {
            Text("Audio reproducido: ${ep.playedClipTitle}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
          }
          Text(
            "Confianzas separadas — ASR ${(ep.asrConfidence * 100).toInt()}% • Intención ${(ep.intentConfidence * 100).toInt()}% • Entidad ${(ep.entityConfidence * 100).toInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )

          if (episodeTurns.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            ExpandableGelCard(
              title = "Conversación (${episodeTurns.size} turno(s))",
              subtitle = episodeTurns.lastOrNull()?.rawTranscript ?: "",
              icon = Icons.Rounded.RecordVoiceOver
            ) {
              episodeTurns.forEach { turn ->
                Text(
                  "${turn.speakerRole}: ${turn.rawTranscript}",
                  style = MaterialTheme.typography.bodySmall,
                  fontWeight = if (turn.speakerRole == "VISITANTE") FontWeight.SemiBold else FontWeight.Normal
                )
                if (turn.decisionReason.isNotBlank()) {
                  Text("  ↳ ${turn.decisionReason}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.height(4.dp))
              }
            }
          }

          // Quick One-Tap Operator Controls
          Spacer(modifier = Modifier.height(10.dp))
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(
              onClick = { viewModel.respondEpisodeQuickly(ep.episodeId, AudioSituation.ESPERA_RESPUESTA, ReceptionEpisodeState.WAITING_FOR_RESIDENT) },
              modifier = Modifier.height(42.dp)
            ) {
              Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Espera")
            }
            OutlinedButton(
              onClick = { viewModel.respondEpisodeQuickly(ep.episodeId, AudioSituation.NO_DISPONIBLE, ReceptionEpisodeState.WAITING_FOR_RESIDENT) },
              modifier = Modifier.height(42.dp)
            ) {
              Text("No disponible")
            }
            val targetRes = residents.firstOrNull { it.id == ep.requestedResidentId } ?: residents.firstOrNull()
            if (targetRes != null) {
              OutlinedButton(
                onClick = { viewModel.startInternalCall(targetRes, ep.visitorName, ep.reasonSummary) },
                modifier = Modifier.height(42.dp).testTag("reception_internal_call_btn")
              ) {
                Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Llamar")
              }
            }
            OutlinedButton(
              onClick = { viewModel.requestVisitorAudioConsent(ep.episodeId) },
              modifier = Modifier.height(42.dp)
            ) {
              Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Grabar nota")
            }
            Button(
              onClick = { viewModel.markEpisodeAttended(ep.episodeId) },
              modifier = Modifier.height(42.dp)
            ) {
              Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Atendido")
            }
            TextButton(onClick = { viewModel.cancelEpisode(ep.episodeId) }) {
              Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Cerrar")
            }
          }
        }
      }
    }

    // 3. Explicit Visitor Consent Panel for .m4a Audio Recording
    if (awaitingConsentId != null) {
      val consentEpId = awaitingConsentId!!
      item {
        GelPanel(accentColor = ext.onlineAccent) {
          Text("Autorización del Visitante para Grabar Audio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Text(
            "LIBIAMA no graba mensajes de audio sin confirmación explícita.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = consentChecked, onCheckedChange = { consentChecked = it })
            Text("El visitante acepta grabar su nota de audio en el centro local.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GelFloatingButton(
              text = if (isRecording) "Detener y Guardar" else "Grabar Nota",
              icon = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
              enabled = consentChecked || isRecording,
              onClick = {
                if (isRecording) {
                  val res = viewModel.stopRecordingForVisitor()
                  if (res != null) {
                    recordedAudioPath = res.first
                    recordedDuration = res.second
                    viewModel.saveConsentAudioForEpisode(consentEpId, res.first, res.second, currentEpisode?.reasonSummary ?: "")
                    consentChecked = false
                    recordedAudioPath = null
                    recordedDuration = 0
                  }
                } else {
                  runWithMic("consent_rec") { viewModel.startAudioRecording("visitor_consent") }
                }
              },
              modifier = Modifier.weight(1f)
            )
            OutlinedButton(
              onClick = {
                consentChecked = false
                viewModel.cancelVisitorAudioConsent(consentEpId)
              },
              modifier = Modifier.height(48.dp)
            ) {
              Text("Solo texto")
            }
          }
        }
      }
    }

    // 4. Auto-Filled Visitor Mailbox
    item {
      Text("Buzón Automático de Visitas (${messages.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }

    if (messages.isEmpty()) {
      item {
        GelPanel {
          Text(
            "El buzón se llena automáticamente cuando una visita deja un recado, paquete o no recibe respuesta.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    } else {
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
                Text(
                  "Para ${msg.requestedResidentName} • ${dateFmt.format(Date(msg.timestampMillis))}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
            ThreeDotActionMenu(
              actions = listOf(
                ContextMenuAction("Marcar leído", Icons.Rounded.DoneAll) { viewModel.markVisitorRead(msg.id) },
                ContextMenuAction("Eliminar", Icons.Rounded.Delete) { viewModel.deleteVisitorMessage(msg.id) }
              )
            )
          }
          Spacer(modifier = Modifier.height(4.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (msg.intentName.isNotBlank()) StatusPill(label = msg.intentName, color = MaterialTheme.colorScheme.secondary)
            if (msg.deliveryType.isNotBlank()) StatusPill(label = msg.deliveryType, color = MaterialTheme.colorScheme.primary)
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
              Text("Reproducir nota autorizada (${msg.durationSeconds}s)")
            }
          }
        }
      }
    }
  }

  if (showConversationSimulator) {
    AlertDialog(
      onDismissRequest = { showConversationSimulator = false },
      title = { Text("Simular conversación") },
      text = {
        Column {
          Text(
            "Escribe lo que diría una visita y comprueba cómo lo interpreta LIBIAMA. Esta prueba no abre el micrófono, no reproduce audios y no envía notificaciones reales.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Spacer(modifier = Modifier.height(10.dp))
          if (simulatorHistory.isNotEmpty()) {
            simulatorHistory.takeLast(8).forEach { line ->
              Text(line, style = MaterialTheme.typography.bodySmall)
              Spacer(modifier = Modifier.height(4.dp))
            }
            TextButton(onClick = { simulatorHistory = emptyList() }) {
              Text("Limpiar conversación")
            }
          }
          OutlinedTextField(
            value = simulatorDraft,
            onValueChange = { simulatorDraft = it },
            label = { Text("Frase del visitante") },
            modifier = Modifier.fillMaxWidth()
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            val phrase = simulatorDraft.trim()
            if (phrase.isNotBlank()) {
              val parsed = IntentEntityParser.parse(phrase, emptyList(), residents)
              val resident = parsed.requestedResident?.name ?: "No identificado"
              simulatorHistory = simulatorHistory + listOf(
                "Visitante: ${phrase}",
                "LIBIAMA (simulado): ${parsed.suggestedSituation.suggestedScript}",
                "Intención: ${parsed.intent.label} • Familiar: ${resident}"
              )
              simulatorDraft = ""
            }
          }
        ) { Text("Probar frase") }
      },
      dismissButton = {
        TextButton(onClick = { showConversationSimulator = false }) { Text("Cerrar") }
      }
    )
  }

  // Secondary optional dialog for manually typing a mailbox record if needed
  if (showManualEntryDialog) {
    var visitorName by remember { mutableStateOf("") }
    var targetResident by remember { mutableStateOf(residents.firstOrNull()?.name ?: "Hogar") }
    var note by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showManualEntryDialog = false },
      title = { Text("Registro Manual en Buzón") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = visitorName, onValueChange = { visitorName = it }, label = { Text("Nombre del visitante") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = targetResident, onValueChange = { targetResident = it }, label = { Text("Destinatario") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Recado o detalle") }, modifier = Modifier.fillMaxWidth())
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.submitVisitorMessage(visitorName, targetResident, note, null, 0, false)
            showManualEntryDialog = false
          },
          enabled = note.isNotBlank() || visitorName.isNotBlank()
        ) { Text("Guardar") }
      },
      dismissButton = { TextButton(onClick = { showManualEntryDialog = false }) { Text("Cancelar") } }
    )
  }
}
