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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import com.example.data.db.AudioClipEntity
import com.example.data.model.AudioClipCategory
import com.example.data.model.AudioSelectionMode
import com.example.data.model.AudioSituation
import com.example.ui.LibiamaViewModel
import com.example.ui.components.ContextMenuAction
import com.example.ui.components.ExpandableGelCard
import com.example.ui.components.GelFloatingButton
import com.example.ui.components.GelPanel
import com.example.ui.components.StatusPill
import com.example.ui.components.ThreeDotActionMenu
import com.example.ui.theme.LocalLibiamaColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AudiosScreen(viewModel: LibiamaViewModel) {
  val context = LocalContext.current
  val ext = LocalLibiamaColors.current
  val clips by viewModel.audioClips.collectAsStateWithLifecycle()
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val isRecording by viewModel.isRecordingAudio.collectAsStateWithLifecycle()
  val isPlaying by viewModel.isPlayingAudio.collectAsStateWithLifecycle()
  val playingTitle by viewModel.playingClipTitle.collectAsStateWithLifecycle()

  var selectedCategory by remember { mutableStateOf<AudioClipCategory?>(null) }
  var pendingRecordSituation by remember { mutableStateOf<AudioSituation?>(null) }
  var replacingClipId by remember { mutableStateOf<Long?>(null) }
  var showRecordSaveDialog by remember { mutableStateOf(false) }

  var pendingImportSituation by remember { mutableStateOf<AudioSituation?>(null) }
  var showImportDialog by remember { mutableStateOf<android.net.Uri?>(null) }
  var renamingClip by remember { mutableStateOf<AudioClipEntity?>(null) }

  val spokenSituations = remember { AudioSituation.entries.filter { it.isSpokenReceptionPrompt } }
  val recordedSituationsCount = remember(clips, spokenSituations) {
    spokenSituations.count { sit -> clips.any { it.situation == sit && it.isHumanRecording && !it.filePath.isNullOrBlank() } }
  }

  val micLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) {
      val sit = pendingRecordSituation ?: AudioSituation.SALUDO_INICIAL
      viewModel.startAudioRecording("sit_${sit.name.lowercase()}")
    }
  }

  val importAudioLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) showImportDialog = uri
  }

  fun startGuidedRecording(sit: AudioSituation, replaceId: Long? = null) {
    pendingRecordSituation = sit
    replacingClipId = replaceId
    val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    if (ok) {
      viewModel.startAudioRecording("sit_${sit.name.lowercase()}")
    } else {
      micLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
  }

  val filtered = if (selectedCategory == null) clips else clips.filter { it.category == selectedCategory }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    // 1. Human Audio Header + Progress + Global Actions
    item {
      GelPanel(accentColor = MaterialTheme.colorScheme.primary) {
        Text("21 Situaciones en Voz Humana Real", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          "LIBIAMA nunca usa TTS ni sustituye frases habladas por tonos. Graba o importa tu voz real para cada situación de recepción.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            "Progreso humano: $recordedSituationsCount de ${spokenSituations.size} situaciones listas",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
          )
          StatusPill(
            label = if (recordedSituationsCount == spokenSituations.size) "Completo" else "Faltan ${spokenSituations.size - recordedSituationsCount}",
            color = if (recordedSituationsCount == spokenSituations.size) ext.onlineAccent else ext.warningAccent
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
          progress = { recordedSituationsCount.toFloat() / spokenSituations.size.coerceAtLeast(1).toFloat() },
          modifier = Modifier.fillMaxWidth().height(8.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          GelFloatingButton(
            text = if (isRecording) "Detener y Guardar" else "Grabar Libre",
            icon = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
            onClick = {
              if (isRecording) {
                showRecordSaveDialog = true
              } else {
                startGuidedRecording(AudioSituation.SALUDO_INICIAL, null)
              }
            },
            modifier = Modifier.weight(1f),
            testTag = "audios_record_btn"
          )
          OutlinedButton(
            onClick = {
              pendingImportSituation = AudioSituation.SALUDO_INICIAL
              importAudioLauncher.launch(arrayOf("audio/*"))
            },
            modifier = Modifier.weight(1f).height(48.dp).testTag("audios_import_btn")
          ) {
            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Importar")
          }
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
          onClick = { viewModel.shareHumanClipsToDevices() },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("audios_share_devices_btn")
        ) {
          Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Compartir grabaciones a dispositivos autorizados")
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text("Selección cuando hay varios audios en una situación:", style = MaterialTheme.typography.labelMedium)
        Spacer(modifier = Modifier.height(4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          AudioSelectionMode.entries.forEach { mode ->
            FilterChip(
              selected = settings.audioSelectionMode == mode,
              onClick = { viewModel.setAudioSelectionMode(mode) },
              label = { Text(mode.label) }
            )
          }
        }
      }
    }

    if (isRecording) {
      item {
        GelPanel(accentColor = ext.recordAccent) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                "Grabando voz para: ${pendingRecordSituation?.label ?: "Audio"}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = ext.recordAccent
              )
              pendingRecordSituation?.suggestedScript?.let { script ->
                Text("Guion sugerido: \"$script\"", style = MaterialTheme.typography.bodySmall)
              }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = { showRecordSaveDialog = true }) {
              Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Guardar")
            }
          }
        }
      }
    }

    if (isPlaying) {
      item {
        GelPanel(accentColor = MaterialTheme.colorScheme.primary) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Reproduciendo: ${playingTitle ?: "Audio"}", style = MaterialTheme.typography.labelLarge)
            OutlinedButton(onClick = { viewModel.stopPlayback() }) {
              Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Detener")
            }
          }
        }
      }
    }

    // 2. Guided Checklist for all 21 Spoken Situations
    item {
      ExpandableGelCard(
        title = "Lista Guiada de las 21 Situaciones",
        subtitle = "$recordedSituationsCount/${spokenSituations.size} con audio humano • Toca para grabar o sustituir una por una",
        icon = Icons.Rounded.RecordVoiceOver,
        initiallyExpanded = recordedSituationsCount < spokenSituations.size,
        trailingBadge = {
          StatusPill(
            label = "$recordedSituationsCount/${spokenSituations.size}",
            color = if (recordedSituationsCount == spokenSituations.size) ext.onlineAccent else ext.warningAccent
          )
        }
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          spokenSituations.forEach { sit ->
            val sitClips = clips.filter { it.situation == sit && it.isHumanRecording && !it.filePath.isNullOrBlank() }
            val primaryClip = sitClips.firstOrNull()
            GelPanel(
              accentColor = if (primaryClip != null) ext.onlineAccent else ext.warningAccent,
              contentPadding = PaddingValues(12.dp)
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
              ) {
                Text(sit.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                StatusPill(
                  label = if (primaryClip != null) "Grabación humana (${sitClips.size})" else "Falta grabar",
                  color = if (primaryClip != null) ext.onlineAccent else ext.warningAccent
                )
              }
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                "Guion: \"${sit.suggestedScript}\"",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
              Spacer(modifier = Modifier.height(8.dp))
              FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                  onClick = {
                    if (isRecording) showRecordSaveDialog = true
                    else startGuidedRecording(sit, primaryClip?.id)
                  },
                  modifier = Modifier.height(40.dp).testTag("sit_record_${sit.name.lowercase()}")
                ) {
                  Icon(
                    imageVector = if (primaryClip != null) Icons.Rounded.Mic else Icons.Rounded.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                  )
                  Spacer(Modifier.width(4.dp))
                  Text(if (primaryClip != null) "Reemplazar" else "Grabar voz")
                }
                OutlinedButton(
                  onClick = {
                    pendingImportSituation = sit
                    importAudioLauncher.launch(arrayOf("audio/*"))
                  },
                  modifier = Modifier.height(40.dp)
                ) {
                  Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Importar")
                }
                if (primaryClip != null) {
                  OutlinedButton(
                    onClick = { viewModel.playAudioClip(primaryClip) },
                    modifier = Modifier.height(40.dp)
                  ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Escuchar")
                  }
                }
              }
            }
          }
        }
      }
    }

    // 3. Category Filter & Full Clips Library
    item {
      Text("Biblioteca Completa (${clips.size} audios)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
      Spacer(modifier = Modifier.height(6.dp))
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          FilterChip(selected = selectedCategory == null, onClick = { selectedCategory = null }, label = { Text("Todas (${clips.size})") })
        }
        items(AudioClipCategory.entries) { cat ->
          FilterChip(selected = selectedCategory == cat, onClick = { selectedCategory = cat }, label = { Text(cat.label) })
        }
      }
    }

    if (filtered.isEmpty()) {
      item {
        GelPanel {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = ext.warningAccent)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              "No hay grabaciones en esta categoría aún. Usa 'Grabar voz' o 'Importar' arriba para añadir tu propia voz.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    } else {
      items(filtered, key = { it.id }) { clip ->
        GelPanel(contentPadding = PaddingValues(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(
              imageVector = if (clip.isHumanRecording) Icons.Rounded.CheckCircle else Icons.Rounded.GraphicEq,
              contentDescription = null,
              tint = if (clip.isHumanRecording) ext.onlineAccent else MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(clip.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (clip.isFallback) StatusPill(label = "Respaldo humano", color = ext.onlineAccent)
              }
              Text(
                "${clip.category.label} • ${clip.situation.label} • ${clip.durationSeconds}s • ${if (clip.isHumanRecording) "Voz humana" else "Timbre/Sistema"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            IconButton(onClick = { viewModel.playAudioClip(clip) }) {
              Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = MaterialTheme.colorScheme.primary)
            }
            ThreeDotActionMenu(
              actions = listOf(
                ContextMenuAction("Renombrar audio", Icons.Rounded.Edit) { renamingClip = clip },
                ContextMenuAction("Usar como respaldo humano", Icons.Rounded.Shield) { viewModel.setFallbackAudio(clip.id) },
                ContextMenuAction("Eliminar audio", Icons.Rounded.Delete) { viewModel.deleteAudioClip(clip.id) }
              )
            )
          }
        }
      }
    }
  }

  if (showRecordSaveDialog) {
    val initSit = pendingRecordSituation ?: AudioSituation.SALUDO_INICIAL
    var sit by remember(initSit) { mutableStateOf(initSit) }
    var cat by remember(initSit) { mutableStateOf(initSit.defaultCategory) }
    var title by remember(initSit) { mutableStateOf(initSit.label) }
    AlertDialog(
      onDismissRequest = {
        viewModel.stopAndSaveAudioRecording(title, cat, sit, replacingClipId)
        replacingClipId = null
        showRecordSaveDialog = false
      },
      title = { Text("Guardar Grabación Humana") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nombre del audio") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          Text("Situación asignada:", style = MaterialTheme.typography.labelMedium)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(AudioSituation.entries) { s ->
              FilterChip(
                selected = sit == s,
                onClick = {
                  sit = s
                  cat = s.defaultCategory
                  if (title.isBlank() || AudioSituation.entries.any { it.label == title }) {
                    title = s.label
                  }
                },
                label = { Text(s.label) }
              )
            }
          }
          Text("Categoría:", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AudioClipCategory.entries.forEach { c ->
              FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c.label) })
            }
          }
        }
      },
      confirmButton = {
        Button(onClick = {
          viewModel.stopAndSaveAudioRecording(title, cat, sit, replacingClipId)
          replacingClipId = null
          showRecordSaveDialog = false
        }) { Text("Guardar") }
      }
    )
  }

  showImportDialog?.let { uri ->
    val initSit = pendingImportSituation ?: AudioSituation.SALUDO_INICIAL
    var sit by remember(initSit) { mutableStateOf(initSit) }
    var cat by remember(initSit) { mutableStateOf(initSit.defaultCategory) }
    var title by remember(initSit) { mutableStateOf(initSit.label) }
    AlertDialog(
      onDismissRequest = { showImportDialog = null },
      title = { Text("Importar Audio Humano") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nombre en biblioteca") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          Text("Situación asignada:", style = MaterialTheme.typography.labelMedium)
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(AudioSituation.entries) { s ->
              FilterChip(
                selected = sit == s,
                onClick = {
                  sit = s
                  cat = s.defaultCategory
                  title = s.label
                },
                label = { Text(s.label) }
              )
            }
          }
          Text("Categoría:", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AudioClipCategory.entries.forEach { c ->
              FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c.label) })
            }
          }
        }
      },
      confirmButton = {
        Button(onClick = {
          viewModel.importAudioFile(uri, title, cat, sit)
          showImportDialog = null
        }) { Text("Importar") }
      },
      dismissButton = { TextButton(onClick = { showImportDialog = null }) { Text("Cancelar") } }
    )
  }

  renamingClip?.let { clip ->
    var newName by remember(clip.id) { mutableStateOf(clip.title) }
    AlertDialog(
      onDismissRequest = { renamingClip = null },
      title = { Text("Renombrar Audio") },
      text = {
        OutlinedTextField(
          value = newName,
          onValueChange = { newName = it },
          label = { Text("Nuevo título") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth()
        )
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.renameAudioClip(clip, newName)
            renamingClip = null
          },
          enabled = newName.isNotBlank()
        ) { Text("Guardar") }
      },
      dismissButton = { TextButton(onClick = { renamingClip = null }) { Text("Cancelar") } }
    )
  }
}
