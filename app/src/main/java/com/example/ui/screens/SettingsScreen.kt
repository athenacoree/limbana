package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.example.data.model.AudioOutputRoute
import com.example.data.model.DeviceRole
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
  val caps by viewModel.liveCapabilities.collectAsStateWithLifecycle()
  val channelHealth by viewModel.channelHealth.collectAsStateWithLifecycle()
  val isModelLoadedInRam by viewModel.isModelLoadedInRam.collectAsStateWithLifecycle()
  val isImportingVosk by viewModel.isImportingVosk.collectAsStateWithLifecycle()
  val asrMode by viewModel.asrEngineMode.collectAsStateWithLifecycle()
  val voiceStatus by viewModel.voiceStatusNote.collectAsStateWithLifecycle()
  val lastMatch by viewModel.lastPhraseMatch.collectAsStateWithLifecycle()

  var nodeNameDraft by remember(settings.nodeName) { mutableStateOf(settings.nodeName) }
  var tokenDraft by remember(settings.homeAuthToken) { mutableStateOf(settings.homeAuthToken) }
  var phraseTestDraft by remember { mutableStateOf("") }
  var smsTestSender by remember { mutableStateOf("") }
  var smsTestBody by remember { mutableStateOf("") }

  val permissionsList = remember {
    buildList {
      add(Manifest.permission.RECORD_AUDIO to "Micrófono (golpes, voz y llamadas)")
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
  ) {
    viewModel.refreshDiagnostics()
  }

  val voskZipLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) viewModel.importVoskModelZip(uri)
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    // 1. Rol e Identidad del Equipo
    item {
      GelPanel(accentColor = MaterialTheme.colorScheme.primary) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(modifier = Modifier.width(8.dp))
          Text("1. Rol e Identidad del Equipo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Auto-inicio al encender el teléfono", style = MaterialTheme.typography.titleSmall)
            Text("Reanuda el centro LIBIAMA automáticamente tras reiniciar", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Switch(checked = settings.autoStartOnBoot, onCheckedChange = { viewModel.setAutoStartOnBoot(it) })
        }
      }
    }

    // 2. Apariencia
    item {
      GelPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(modifier = Modifier.width(8.dp))
          Text("2. Apariencia y Gel Visual", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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

    // 3. Seguridad LAN y Token
    item {
      GelPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(modifier = Modifier.width(8.dp))
          Text("3. Seguridad LAN y Cifrado UDP", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          "Toda llamada UDP usa AES-128-GCM con protección anti-repetición derivada del código secreto del hogar.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(
            value = tokenDraft,
            onValueChange = { tokenDraft = it },
            label = { Text("Código secreto del hogar") },
            leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          Button(onClick = { viewModel.setHomeAuthToken(tokenDraft) }, modifier = Modifier.height(48.dp)) {
            Text("Aplicar")
          }
        }
      }
    }

    // 4. Reconocimiento Android principal y Vosk opcional
    item {
      GelPanel {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Text("4. Reconocimiento de voz", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          }
          StatusPill(
            label = when {
              caps.hasAndroid12OnDeviceSpeech -> "Android local disponible"
              caps.hasSystemSpeechService -> "Servicio Android disponible"
              else -> "Android no disponible"
            },
            color = if (caps.hasSystemSpeechService) ext.onlineAccent else ext.warningAccent
          )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          "Android es el motor principal. Vosk solo se carga como respaldo si Android falla y hay memoria suficiente. RAM libre: ${caps.availableRamMb} MB • Motor actual: ${asrMode.label}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(voiceStatus, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = { voskZipLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
            enabled = !isImportingVosk,
            modifier = Modifier.weight(1f).height(48.dp).testTag("import_vosk_zip_btn")
          ) {
            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isImportingVosk) "Importando..." else "Importar Vosk ZIP")
          }
          OutlinedButton(
            onClick = { viewModel.unloadVoskModelNow() },
            enabled = isModelLoadedInRam,
            modifier = Modifier.weight(1f).height(48.dp).testTag("unload_vosk_ram_btn")
          ) {
            Text("Liberar RAM")
          }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Respaldo en Modo Ligero", style = MaterialTheme.typography.titleSmall)
            Text("Mantiene las funciones esenciales si ningún motor de texto puede escuchar", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Switch(checked = settings.lightweightAsrFallbackEnabled, onCheckedChange = { viewModel.setLightweightAsrFallback(it) })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Optimización RAM / Batería (J4 / Redmi A2)", style = MaterialTheme.typography.titleSmall)
            Text("Desactiva desenfoque pesado y acelera liberación de memoria", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Switch(checked = settings.lowPowerOptimization, onCheckedChange = { viewModel.setLowPowerOptimization(it) })
        }
      }
    }

    // 5. Audio, MFCC Experimental y Privacidad en Pantalla Bloqueada
    item {
      GelPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(modifier = Modifier.width(8.dp))
          Text("5. Audio, MFCC y Privacidad", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text("Ruta de salida de audio:", style = MaterialTheme.typography.labelMedium)
        Spacer(modifier = Modifier.height(4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          AudioOutputRoute.entries.forEach { route ->
            FilterChip(
              selected = settings.audioOutputRoute == route,
              onClick = { viewModel.setAudioOutputRoute(route) },
              label = { Text(route.label) }
            )
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Ocultar detalles en pantalla bloqueada", style = MaterialTheme.typography.titleSmall)
            Text("Muestra solo aviso discreto hasta desbloquear", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Switch(checked = settings.lockScreenPrivacyHideDetails, onCheckedChange = { viewModel.setLockScreenPrivacyHideDetails(it) })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Perfil acústico MFCC (Experimental)", style = MaterialTheme.typography.titleSmall)
            Text("Orientativo y opcional; nunca reemplaza ni bloquea visitas", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          Switch(checked = settings.experimentalSpeakerIdEnabled, onCheckedChange = { viewModel.setExperimentalSpeakerId(it) })
        }
      }
    }

    // 6. Códigos SMS
    item {
      GelPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Rounded.Sms, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Spacer(modifier = Modifier.width(8.dp))
          Text("6. Comandos SMS", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("Interpretar SMS automáticamente", style = MaterialTheme.typography.bodyMedium)
          Switch(checked = settings.smsAutoParseEnabled, onCheckedChange = { viewModel.setSmsAutoParse(it) })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
          Text("Exigir código secreto en el SMS", style = MaterialTheme.typography.bodyMedium)
          Switch(checked = settings.smsRequireToken, onCheckedChange = { viewModel.setSmsRequireToken(it) })
        }
      }
    }

    // 7. Permisos y 6 Canales de Notificación (Android 8-15)
    item {
      GelPanel {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(8.dp))
            Text("7. Permisos y 6 Canales Android", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          }
          OutlinedButton(onClick = { viewModel.refreshDiagnostics() }, modifier = Modifier.height(36.dp)) {
            Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar", modifier = Modifier.size(16.dp))
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        permissionsList.forEach { (perm, desc) ->
          val granted = ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(desc, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            StatusPill(label = if (granted) "Concedido" else "Pendiente", color = if (granted) ext.onlineAccent else ext.warningAccent)
          }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text("Pantalla completa en llamadas (Android 14+)", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            StatusPill(
              label = if (caps.canUseFullScreenCalls) "Permitida" else "Notif. CallStyle",
              color = if (caps.canUseFullScreenCalls) ext.onlineAccent else ext.warningAccent
            )
          }
          if (!caps.canUseFullScreenCalls) {
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedButton(
              onClick = {
                val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                  data = Uri.parse("package:${context.packageName}")
                  addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(intent) }
              },
              modifier = Modifier.fillMaxWidth()
            ) {
              Text("Autorizar pantalla completa en ajustes de Android")
            }
          }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text("Salud de los 6 canales:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(4.dp))
        channelHealth.forEach { ch ->
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
              Spacer(Modifier.width(6.dp))
              Text(ch.label, style = MaterialTheme.typography.bodySmall)
            }
            StatusPill(
              label = if (ch.enabledInSystem) "Activo" else "Silenciado",
              color = if (ch.enabledInSystem) ext.onlineAccent else ext.warningAccent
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

    // 8. Diagnóstico y Pruebas (Isolated from main home/reception operation)
    item {
      ExpandableGelCard(
        title = "8. Diagnóstico y Pruebas",
        subtitle = "Pruebas manuales de NLU, SMS y diagnóstico técnico",
        icon = Icons.Rounded.BugReport
      ) {
        Text(
          "Equipo: ${caps.manufacturer} ${caps.model} • Android ${caps.androidVersion} (SDK ${caps.sdkInt})",
          style = MaterialTheme.typography.bodySmall
        )
        Text(
          "RAM total ${caps.totalRamMb} MB • Libre ${caps.availableRamMb} MB • SIM ${if (caps.isSimReady) "Lista" else "Sin SIM"} • Reconocimiento sistema ${if (caps.hasAndroid12OnDeviceSpeech) "On-device" else if (caps.hasSystemSpeechService) "Servicio" else "No"}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(Icons.Rounded.Psychology, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
          Spacer(Modifier.width(6.dp))
          Text("Prueba manual del analizador NLU y flujo de visita:", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          OutlinedTextField(
            value = phraseTestDraft,
            onValueChange = { phraseTestDraft = it },
            label = { Text("Frase de visitante") },
            placeholder = { Text("Ej: Buenas, busco a Carlos de parte de Luis") },
            singleLine = true,
            modifier = Modifier.weight(1f)
          )
          Button(
            onClick = {
              viewModel.processTextCommandDiagnostic(phraseTestDraft, triggerStateMachine = true)
              phraseTestDraft = ""
            },
            enabled = phraseTestDraft.isNotBlank(),
            modifier = Modifier.height(48.dp).testTag("diag_test_nlu_btn")
          ) { Text("Probar") }
        }
        lastMatch?.let { m ->
          Spacer(modifier = Modifier.height(6.dp))
          val intentText = m.parsed?.intent?.label ?: m.detectedIntent
          val confPct = ((m.parsed?.intentConfidence ?: 0f) * 100).toInt()
          Text(
            "Resultado: $intentText • Familiar: ${m.matchedResident?.name ?: "Ninguno"} • Confianza int. $confPct%",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
          )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text("Prueba manual de código SMS:", style = MaterialTheme.typography.labelLarge)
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
            modifier = Modifier.height(48.dp).testTag("diag_test_sms_btn")
          ) { Text("Probar") }
        }
      }
    }
  }
}
