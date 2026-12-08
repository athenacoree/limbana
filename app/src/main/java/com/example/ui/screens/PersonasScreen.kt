package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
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
import com.example.data.db.ResidentEntity
import com.example.data.model.AvailabilityStatus
import com.example.data.model.CommPreference
import com.example.data.model.FamilyRole
import com.example.ui.LibiamaViewModel
import com.example.ui.components.ContextMenuAction
import com.example.ui.components.ExpandableGelCard
import com.example.ui.components.GelFloatingButton
import com.example.ui.components.GelPanel
import com.example.ui.components.ResidentAvatar
import com.example.ui.components.StatusPill
import com.example.ui.components.ThreeDotActionMenu
import com.example.ui.theme.LocalLibiamaColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonasScreen(viewModel: LibiamaViewModel) {
  val context = LocalContext.current
  val ext = LocalLibiamaColors.current
  val residents by viewModel.residents.collectAsStateWithLifecycle()
  val voiceProfiles by viewModel.voiceProfiles.collectAsStateWithLifecycle()
  val clips by viewModel.audioClips.collectAsStateWithLifecycle()
  val isEnrolling by viewModel.isEnrollingVoice.collectAsStateWithLifecycle()

  var editingResident by remember { mutableStateOf<ResidentEntity?>(null) }
  var showCreateDialog by remember { mutableStateOf(false) }
  var photoTarget by remember { mutableStateOf<ResidentEntity?>(null) }
  var pendingEnrollTarget by remember { mutableStateOf<ResidentEntity?>(null) }
  var smsTarget by remember { mutableStateOf<ResidentEntity?>(null) }

  val photoPickerLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    val target = photoTarget
    if (uri != null && target != null) {
      viewModel.assignResidentPhoto(target, uri)
    }
    photoTarget = null
  }

  val micLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission()
  ) { granted ->
    if (granted) pendingEnrollTarget?.let { viewModel.enrollSpeakerProfile(it) }
    pendingEnrollTarget = null
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Gestión Familiar", style = MaterialTheme.typography.headlineSmall)
          Text("Roles, fotos, perfiles de voz, horarios y reglas individuales", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        GelFloatingButton(
          text = "Agregar",
          icon = Icons.Rounded.Add,
          onClick = { showCreateDialog = true },
          testTag = "add_persona_btn"
        )
      }
    }

    if (residents.isEmpty()) {
      item {
        GelPanel {
          Text("Sin integrantes registrados todavía", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            "Agrega administradores o miembros autorizados del hogar con su teléfono, horarios de disponibilidad, foto y perfil de voz opcional.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    } else {
      items(residents, key = { it.id }) { res ->
        val hasVoiceProfile = voiceProfiles.any { it.residentId == res.id }
        val preferredClipTitle = clips.firstOrNull { it.id == res.preferredAudioId }?.title

        GelPanel {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
          ) {
            ResidentAvatar(name = res.name, photoPath = res.photoPath, size = 50.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(res.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                StatusPill(
                  label = res.familyRole.label,
                  color = if (res.familyRole == FamilyRole.ADMIN) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                )
              }
              Text("${res.roleLabel} • ${res.phoneNumber.ifBlank { "Sin teléfono" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ThreeDotActionMenu(
              actions = listOf(
                ContextMenuAction("Cambiar fotografía", Icons.Rounded.PhotoCamera) {
                  photoTarget = res
                  photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                ContextMenuAction("Editar datos y reglas", Icons.Rounded.Edit) { editingResident = res },
                ContextMenuAction("Registrar perfil de voz", Icons.Rounded.Fingerprint) {
                  val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                  if (ok) viewModel.enrollSpeakerProfile(res)
                  else {
                    pendingEnrollTarget = res
                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                  }
                },
                ContextMenuAction("Enviar SMS", Icons.Rounded.Sms) { smsTarget = res },
                ContextMenuAction("Eliminar integrante", Icons.Rounded.Delete) { viewModel.deleteResident(res.id) }
              )
            )
          }

          Spacer(modifier = Modifier.height(10.dp))
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AvailabilityStatus.entries.forEach { st ->
              FilterChip(
                selected = res.availability == st,
                onClick = { viewModel.updateAvailability(res, st) },
                label = { Text(st.label, style = MaterialTheme.typography.labelMedium) }
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          ExpandableGelCard(
            title = "Horarios, Dispositivo y Permisos",
            subtitle = String.format("%02d:%02d - %02d:%02d • %s", res.scheduleStartHour, res.scheduleStartMinute, res.scheduleEndHour, res.scheduleEndMinute, res.commPreference.label),
            icon = Icons.Rounded.Schedule
          ) {
            Text("Equipo asociado: ${res.linkedDeviceName.ifBlank { "No asignado" }}", style = MaterialTheme.typography.bodySmall)
            Text("Alias de voz: ${res.voiceAliases.ifBlank { "Nombre principal" }}", style = MaterialTheme.typography.bodySmall)
            Text("Perfil acústico de voz: ${if (hasVoiceProfile) "Registrado (orientativo)" else "Sin registrar"}", style = MaterialTheme.typography.bodySmall)
            if (!preferredClipTitle.isNullOrBlank()) {
              Text("Audio personalizado: $preferredClipTitle", style = MaterialTheme.typography.bodySmall)
            }
            if (res.individualRuleNote.isNotBlank()) {
              Text("Regla individual: ${res.individualRuleNote}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Text(
              "Permisos: ${if (res.canAnswerCalls) "Atender llamadas" else "Sin llamadas"} • ${if (res.canSendSmsCommands) "Comandos SMS autorizados" else "Sin comandos SMS"}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = { viewModel.startInternalCall(res, "Centro Hogar", "Llamada desde directorio") },
                modifier = Modifier.weight(1f).height(46.dp)
              ) {
                Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Llamar")
              }
              OutlinedButton(
                onClick = {
                  val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                  if (ok) viewModel.enrollSpeakerProfile(res)
                  else {
                    pendingEnrollTarget = res
                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                  }
                },
                enabled = !isEnrolling,
                modifier = Modifier.weight(1f).height(46.dp)
              ) {
                Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isEnrolling) "Grabando..." else "Grabar Voz")
              }
            }
          }
        }
      }
    }
  }

  if (showCreateDialog || editingResident != null) {
    ResidentEditorDialog(
      initial = editingResident,
      clips = clips,
      onDismiss = {
        showCreateDialog = false
        editingResident = null
      },
      onSave = { updated ->
        viewModel.saveResident(updated)
        showCreateDialog = false
        editingResident = null
      }
    )
  }

  smsTarget?.let { target ->
    var body by remember { mutableStateOf("LIBIAMA: Aviso desde el centro del hogar.") }
    AlertDialog(
      onDismissRequest = { smsTarget = null },
      title = { Text("Enviar SMS a ${target.name}") },
      text = {
        OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Mensaje SMS vía SIM") }, modifier = Modifier.fillMaxWidth())
      },
      confirmButton = {
        Button(onClick = {
          viewModel.sendSmsToResident(target, body)
          smsTarget = null
        }) { Text("Enviar") }
      },
      dismissButton = { TextButton(onClick = { smsTarget = null }) { Text("Cancelar") } }
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResidentEditorDialog(
  initial: ResidentEntity?,
  clips: List<com.example.data.db.AudioClipEntity>,
  onDismiss: () -> Unit,
  onSave: (ResidentEntity) -> Unit
) {
  var name by remember { mutableStateOf(initial?.name ?: "") }
  var roleLabel by remember { mutableStateOf(initial?.roleLabel ?: "Familiar") }
  var familyRole by remember { mutableStateOf(initial?.familyRole ?: FamilyRole.AUTHORIZED) }
  var phone by remember { mutableStateOf(initial?.phoneNumber ?: "") }
  var aliases by remember { mutableStateOf(initial?.voiceAliases ?: "") }
  var linkedDev by remember { mutableStateOf(initial?.linkedDeviceName ?: "") }
  var startH by remember { mutableStateOf((initial?.scheduleStartHour ?: 8).toString()) }
  var endH by remember { mutableStateOf((initial?.scheduleEndHour ?: 21).toString()) }
  var commPref by remember { mutableStateOf(initial?.commPreference ?: CommPreference.WIFI_CALL) }
  var selectedClipId by remember { mutableStateOf(initial?.preferredAudioId) }
  var ruleNote by remember { mutableStateOf(initial?.individualRuleNote ?: "") }
  var canCalls by remember { mutableStateOf(initial?.canAnswerCalls ?: true) }
  var canSms by remember { mutableStateOf(initial?.canSendSmsCommands ?: false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "Nueva Persona" else "Editar Persona") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre completo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = roleLabel, onValueChange = { roleLabel = it }, label = { Text("Parentesco o función") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Rol en LIBIAMA:", style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FamilyRole.entries.forEach { r ->
            FilterChip(selected = familyRole == r, onClick = { familyRole = r }, label = { Text(r.label) })
          }
        }
        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Número telefónico") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = linkedDev, onValueChange = { linkedDev = it }, label = { Text("Dispositivo asociado (ej: Redmi 10A)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = aliases, onValueChange = { aliases = it }, label = { Text("Nombres/alias por voz") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = startH, onValueChange = { startH = it }, label = { Text("Inicio (0-23h)") }, singleLine = true, modifier = Modifier.weight(1f))
          OutlinedTextField(value = endH, onValueChange = { endH = it }, label = { Text("Fin (0-23h)") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Text("Preferencia de comunicación:", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          CommPreference.entries.forEach { pref ->
            FilterChip(selected = commPref == pref, onClick = { commPref = pref }, label = { Text(pref.label) })
          }
        }
        if (clips.isNotEmpty()) {
          Text("Audio personalizado:", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            clips.take(4).forEach { c ->
              FilterChip(selected = selectedClipId == c.id, onClick = { selectedClipId = if (selectedClipId == c.id) null else c.id }, label = { Text(c.title) })
            }
          }
        }
        OutlinedTextField(value = ruleNote, onValueChange = { ruleNote = it }, label = { Text("Regla individual (opcional)") }, modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(checked = canCalls, onCheckedChange = { canCalls = it })
          Text("Puede atender llamadas internas", style = MaterialTheme.typography.bodySmall)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(checked = canSms, onCheckedChange = { canSms = it })
          Text("Autorizado para comandos SMS", style = MaterialTheme.typography.bodySmall)
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            (initial ?: ResidentEntity(name = name, roleLabel = roleLabel, phoneNumber = phone)).copy(
              name = name.trim(),
              roleLabel = roleLabel.trim().ifBlank { "Familiar" },
              familyRole = familyRole,
              phoneNumber = phone.trim(),
              voiceAliases = aliases.trim(),
              linkedDeviceName = linkedDev.trim(),
              scheduleStartHour = (startH.toIntOrNull() ?: 8).coerceIn(0, 23),
              scheduleEndHour = (endH.toIntOrNull() ?: 21).coerceIn(0, 23),
              commPreference = commPref,
              preferredAudioId = selectedClipId,
              individualRuleNote = ruleNote.trim(),
              canAnswerCalls = canCalls,
              canSendSmsCommands = canSms
            )
          )
        },
        enabled = name.isNotBlank()
      ) { Text("Guardar") }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
  )
}
