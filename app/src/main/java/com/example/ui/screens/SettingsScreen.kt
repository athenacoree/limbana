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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.VerifiedUser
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DeviceRole
import com.example.data.model.SmsActionType
import com.example.data.model.ThemeMode
import com.example.ui.LibiamaViewModel
import com.example.ui.components.ExpandableGelCard
import com.example.ui.components.GelPanel
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalLibiamaColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(viewModel: LibiamaViewModel) {
  val context = LocalContext.current
  val ext = LocalLibiamaColors.current
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val smsRules by viewModel.smsRules.collectAsStateWithLifecycle()
  val clips by viewModel.audioClips.collectAsStateWithLifecycle()

  var nodeNameDraft by remember(settings.nodeName) { mutableStateOf(settings.nodeName) }
  var tokenDraft by remember(settings.homeAuthToken) { mutableStateOf(settings.homeAuthToken) }
  var smsTestSender by remember { mutableStateOf("") }
  var smsTestBody by remember { mutableStateOf("") }
  var showAddSmsRule by remember { mutableStateOf(false) }

  var ruleCode by remember { mutableStateOf("ABRIR1") }
  var ruleTitle by remember { mutableStateOf("") }
  var ruleAction by remember { mutableStateOf(SmsActionType.PLAY_SITUATION_AUDIO) }
  var rulePayload by remember { mutableStateOf("") }
  var ruleClipId by remember { mutableStateOf<Long?>(null) }
  var ruleRequireAuth by remember { mutableStateOf(true) }

  val permissionsList = remember {
    buildList {
      add(Manifest.permission.RECORD_AUDIO to "Micrófono (golpes, notas de voz y llamadas)")
      add(Manifest.permission.SEND_SMS to "Enviar SMS (respaldo SIM)")
      add(Manifest.permission.RECEIVE_SMS to "Recibir SMS (códigos de comando)")
      add(Manifest.permission.CALL_PHONE to "Llamadas telefónicas SIM")
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        add(Manifest.permission.BLUETOOTH_CONNECT to "Bluetooth Conectar")
        add(Manifest.permission.BLUETOOTH_SCAN to "Bluetooth Escanear")
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(Manifest.permission.POST_NOTIFICATIONS to "Notificaciones en segundo plano")
      }
    }
  }

  val permLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions()
  ) { }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    // Theme & Visual Style
    item {
      GelPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Apariencia y Tema", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ThemeMode.entries.forEach { mode ->
            FilterChip(
              selected = settings.themeMode == mode,
              onClick = { viewModel.setThemeMode(mode) },
              label = { Text(mode.label) },
              modifier = Modifier.testTag("theme_${mode.name.lowercase()}")
            )
          }
        }
      }
    }

    // Node Identity, Role & Home Security Token
    item {
      GelPanel(accentColor = MaterialTheme.colorScheme.primary) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Identidad del Dispositivo y Seguridad", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          DeviceRole.entries.forEach { role ->
            FilterChip(
              selected = settings.deviceRole == role,
              onClick = { viewModel.setDeviceRole(role) },
              label = { Text(role.label) }
            )
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(
            value = nodeNameDraft,
            onValueChange = { nodeNameDraft = it },
            label = { Text("Nombre del equipo") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          Button(onClick = { viewModel.setNodeName(nodeNameDraft) }, modifier = Modifier.height(48.dp)) {
            Text("Guardar")
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(
            value = tokenDraft,
            onValueChange = { tokenDraft = it },
            label = { Text("Código secreto de autenticación LAN/SMS") },
            leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          Button(onClick = { viewModel.setHomeAuthToken(tokenDraft) }, modifier = Modifier.height(48.dp)) {
            Text("Aplicar")
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Auto-inicio al encender el teléfono", style = MaterialTheme.typography.titleMedium)
            Text("Reanuda el centro LIBIAMA automáticamente tras reiniciar", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Switch(checked = settings.autoStartOnBoot, onCheckedChange = { viewModel.setAutoStartOnBoot(it) })
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Optimización RAM / Batería (J4 / Redmi A2)", style = MaterialTheme.typography.titleMedium)
            Text("Reduce uso de memoria y efectos pesados en equipos de entrada", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Switch(checked = settings.lowPowerOptimization, onCheckedChange = { viewModel.setLowPowerOptimization(it) })
        }
      }
    }

    // SMS Command Rules & Protection
    item {
      ExpandableGelCard(
        title = "Comandos por SMS y Protección",
        subtitle = "${smsRules.count { it.isEnabled }} regla(s) activa(s) • Verificación ${if (settings.smsRequireToken) "estricta" else "abierta"}",
        icon = Icons.Rounded.Sms
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Interpretar SMS automáticamente", style = MaterialTheme.typography.bodyMedium)
          Switch(checked = settings.smsAutoParseEnabled, onCheckedChange = { viewModel.setSmsAutoParse(it) })
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Exigir código secreto en el SMS", style = MaterialTheme.typography.bodyMedium)
          Switch(checked = settings.smsRequireToken, onCheckedChange = { viewModel.setSmsRequireToken(it) })
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
          onClick = { showAddSmsRule = true },
          modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Agregar Código SMS")
        }

        if (smsRules.isNotEmpty()) {
          Spacer(modifier = Modifier.height(8.dp))
          smsRules.forEach { rule ->
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("${rule.code} • ${rule.title}", style = MaterialTheme.typography.labelLarge)
                Text(rule.actionType.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              Switch(checked = rule.isEnabled, onCheckedChange = { viewModel.toggleSmsRule(rule, it) })
              IconButton(onClick = { viewModel.deleteSmsRule(rule.id) }) {
                Icon(Icons.Rounded.Delete, contentDescription = "Eliminar regla SMS")
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text("Evaluador local de comandos SMS:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedTextField(value = smsTestSender, onValueChange = { smsTestSender = it }, label = { Text("Número remitente") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(value = smsTestBody, onValueChange = { smsTestBody = it }, label = { Text("Texto SMS (código)") }, singleLine = true, modifier = Modifier.weight(1f))
          Button(
            onClick = {
              viewModel.testIncomingSmsCode(smsTestSender, smsTestBody)
              smsTestBody = ""
            },
            enabled = smsTestBody.isNotBlank(),
            modifier = Modifier.height(48.dp)
          ) {
            Text("Probar")
          }
        }
      }
    }

    // Runtime Permissions Dashboard
    item {
      GelPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(modifier = Modifier.width(8.dp))
          Text("Permisos de Android", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(8.dp))
        permissionsList.forEach { (perm, desc) ->
          val granted = ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(desc, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            StatusPill(
              label = if (granted) "Concedido" else "Pendiente",
              color = if (granted) ext.onlineAccent else ext.warningAccent
            )
          }
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
          onClick = { permLauncher.launch(permissionsList.map { it.first }.toTypedArray()) },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("request_all_perms_btn")
        ) {
          Text("Solicitar Permisos Pendientes")
        }
      }
    }
  }

  if (showAddSmsRule) {
    AlertDialog(
      onDismissRequest = { showAddSmsRule = false },
      title = { Text("Nuevo Código SMS") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = ruleCode, onValueChange = { ruleCode = it }, label = { Text("Código clave (ej: AVISO1)") }, singleLine = true)
          OutlinedTextField(value = ruleTitle, onValueChange = { ruleTitle = it }, label = { Text("Nombre de la acción") }, singleLine = true)
          OutlinedTextField(value = rulePayload, onValueChange = { rulePayload = it }, label = { Text("Mensaje o detalle") }, singleLine = true)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmsActionType.entries.forEach { act ->
              FilterChip(selected = ruleAction == act, onClick = { ruleAction = act }, label = { Text(act.label) })
            }
          }
          if (ruleAction == SmsActionType.PLAY_SITUATION_AUDIO && clips.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              clips.take(4).forEach { clip ->
                FilterChip(
                  selected = ruleClipId == clip.id,
                  onClick = { ruleClipId = clip.id },
                  label = { Text(clip.title) }
                )
              }
            }
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Solo remitentes autorizados", style = MaterialTheme.typography.bodySmall)
            Switch(checked = ruleRequireAuth, onCheckedChange = { ruleRequireAuth = it })
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.saveSmsRule(ruleCode, ruleTitle, ruleAction, rulePayload, ruleClipId, ruleRequireAuth)
            ruleTitle = ""
            rulePayload = ""
            showAddSmsRule = false
          },
          enabled = ruleCode.isNotBlank() && ruleTitle.isNotBlank()
        ) {
          Text("Guardar")
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddSmsRule = false }) { Text("Cancelar") }
      }
    )
  }
}
