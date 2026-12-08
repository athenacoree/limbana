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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.data.model.AudioClipCategory
import com.example.data.model.AudioSelectionMode
import com.example.data.model.AudioSituation
import com.example.ui.LibiamaViewModel
import com.example.ui.components.ContextMenuAction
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
  var showRecordSaveDialog by remember { mutableStateOf(false) }
  var showImportDialog by remember { mutableStateOf<android.net.Uri?>(null) }

  val micLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) viewModel.startAudioRecording("lib_rec")
  }

  val importAudioLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) showImportDialog = uri
  }

  val filtered = if (selectedCategory == null) clips else clips.filter { it.category == selectedCategory }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    // Top Studio Controls
    item {
      GelPanel {
        Text("Biblioteca de Audios Reales", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
          "Todas las respuestas de LIBIAMA usan grabaciones reales o archivos importados. Sin voces sintéticas.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          GelFloatingButton(
            text = if (isRecording) "Detener y Guardar" else "Grabar Audio",
            icon = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
            onClick = {
              if (isRecording) {
                showRecordSaveDialog = true
              } else {
                val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (ok) viewModel.startAudioRecording("lib_rec")
                else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
              }
            },
            modifier = Modifier.weight(1f),
            testTag = "audios_record_btn"
          )
          OutlinedButton(
            onClick = { importAudioLauncher.launch(arrayOf("audio/*")) },
            modifier = Modifier.weight(1f).height(48.dp).testTag("audios_import_btn")
          ) {
            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Importar")
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text("Selección cuando hay varios audios en una situación:", style = MaterialTheme.typography.labelMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

    // 8 Category Filter Pills
    item {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
          FilterChip(selected = selectedCategory == null, onClick = { selectedCategory = null }, label = { Text("Todas (${clips.size})") })
        }
        items(AudioClipCategory.entries) { cat ->
          FilterChip(selected = selectedCategory == cat, onClick = { selectedCategory = cat }, label = { Text(cat.label) })
        }
      }
    }

    items(filtered, key = { it.id }) { clip ->
      GelPanel(contentPadding = PaddingValues(14.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(modifier = Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(clip.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
              if (clip.isFallback) StatusPill(label = "Respaldo", color = ext.onlineAccent)
            }
            Text(
              "${clip.category.label} • ${clip.situation.label} • ${clip.durationSeconds}s • ${if (clip.filePath != null) "Archivo local" else "Integrado"}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          IconButton(onClick = { viewModel.playAudioClip(clip) }) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir", tint = MaterialTheme.colorScheme.primary)
          }
          ThreeDotActionMenu(
            actions = listOf(
              ContextMenuAction("Usar como audio de respaldo", Icons.Rounded.Shield) { viewModel.setFallbackAudio(clip.id) },
              ContextMenuAction("Eliminar audio", Icons.Rounded.Delete) { viewModel.deleteAudioClip(clip.id) }
            )
          )
        }
      }
    }
  }

  if (showRecordSaveDialog) {
    var title by remember { mutableStateOf("Audio personalizado") }
    var cat by remember { mutableStateOf(AudioClipCategory.PERSONALIZADOS) }
    var sit by remember { mutableStateOf(AudioSituation.BIENVENIDA_VISITA) }
    AlertDialog(
      onDismissRequest = {
        viewModel.stopAndSaveAudioRecording(title, cat, sit)
        showRecordSaveDialog = false
      },
      title = { Text("Guardar Grabación Real") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nombre del audio") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          Text("Categoría:", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AudioClipCategory.entries.forEach { c ->
              FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c.label) })
            }
          }
          Text("Situación asignada:", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AudioSituation.entries.forEach { s ->
              FilterChip(selected = sit == s, onClick = { sit = s }, label = { Text(s.label) })
            }
          }
        }
      },
      confirmButton = {
        Button(onClick = {
          viewModel.stopAndSaveAudioRecording(title, cat, sit)
          showRecordSaveDialog = false
        }) { Text("Guardar") }
      }
    )
  }

  showImportDialog?.let { uri ->
    var title by remember { mutableStateOf("Audio importado") }
    var cat by remember { mutableStateOf(AudioClipCategory.SALUDOS) }
    var sit by remember { mutableStateOf(AudioSituation.BIENVENIDA_VISITA) }
    AlertDialog(
      onDismissRequest = { showImportDialog = null },
      title = { Text("Importar Audio a LIBIAMA") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nombre en biblioteca") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          Text("Categoría:", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AudioClipCategory.entries.forEach { c ->
              FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c.label) })
            }
          }
          Text("Situación:", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AudioSituation.entries.forEach { s ->
              FilterChip(selected = sit == s, onClick = { sit = s }, label = { Text(s.label) })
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
}
