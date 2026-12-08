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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Sms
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
import com.example.data.db.AutomationRuleEntity
import com.example.data.model.AutomationAction
import com.example.data.model.AutomationTrigger
import com.example.data.model.SmsActionType
import com.example.ui.LibiamaViewModel
import com.example.ui.components.ContextMenuAction
import com.example.ui.components.ExpandableGelCard
import com.example.ui.components.GelFloatingButton
import com.example.ui.components.GelPanel
import com.example.ui.components.StatusPill
import com.example.ui.components.ThreeDotActionMenu

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutomationsScreen(viewModel: LibiamaViewModel) {
  val rules by viewModel.automations.collectAsStateWithLifecycle()
  val smsRules by viewModel.smsRules.collectAsStateWithLifecycle()
  val clips by viewModel.audioClips.collectAsStateWithLifecycle()
  val settings by viewModel.settings.collectAsStateWithLifecycle()

  var showCreate by remember { mutableStateOf(false) }
  var editingRule by remember { mutableStateOf<AutomationRuleEntity?>(null) }
  var showAddSmsRule by remember { mutableStateOf(false) }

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
          Text("Reglas Unificadas", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
          Text(
            "Automatizaciones del centro y códigos SMS evaluados en un solo motor local",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        GelFloatingButton(
          text = "Nueva",
          icon = Icons.Rounded.Add,
          onClick = { showCreate = true },
          testTag = "add_automation_btn"
        )
      }
    }

    if (rules.isEmpty()) {
      item {
        GelPanel {
          Text("Sin reglas configuradas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            "Crea reglas para Modo Nocturno, Ausente, Horarios, Visita Detectada, Familiar Resuelto, Persona No Responde o Código SMS.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    } else {
      items(rules, key = { it.id }) { rule ->
        GelPanel {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(rule.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              Text(
                "Si: ${rule.trigger.label}${if (rule.triggerParam.isNotBlank()) " (${rule.triggerParam})" else ""}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
              Text("Hacer: ${rule.action.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
              Text("Ejecuciones: ${rule.executionCount}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = rule.isEnabled, onCheckedChange = { viewModel.toggleAutomation(rule, it) })
            ThreeDotActionMenu(
              actions = listOf(
                ContextMenuAction("Editar regla", Icons.Rounded.Edit) { editingRule = rule },
                ContextMenuAction("Eliminar regla", Icons.Rounded.Delete) { viewModel.deleteAutomation(rule.id) }
              )
            )
          }
        }
      }
    }

    // Unified SMS Command Rules Card
    item {
      ExpandableGelCard(
        title = "Códigos de Respuesta por SMS",
        subtitle = "${smsRules.count { it.isEnabled }} código(s) activo(s) • Seguridad ${if (settings.smsRequireToken) "con token" else "abierta"}",
        icon = Icons.Rounded.Sms,
        trailingBadge = {
          StatusPill(label = "${smsRules.size}", color = MaterialTheme.colorScheme.secondary)
        }
      ) {
        OutlinedButton(
          onClick = { showAddSmsRule = true },
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_sms_rule_from_auto_btn")
        ) {
          Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Nuevo Código SMS")
        }

        if (smsRules.isEmpty()) {
          Spacer(modifier = Modifier.height(8.dp))
          Text("No hay códigos SMS configurados aún.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
          Spacer(modifier = Modifier.height(8.dp))
          smsRules.forEach { sms ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("${sms.code} • ${sms.title}", style = MaterialTheme.typography.labelLarge)
                Text(
                  "${sms.actionType.label}${if (sms.requireAuthorizedSender) " • Solo autorizados" else ""}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
              Switch(checked = sms.isEnabled, onCheckedChange = { viewModel.toggleSmsRule(sms, it) })
              IconButton(onClick = { viewModel.deleteSmsRule(sms.id) }) {
                Icon(Icons.Rounded.Delete, contentDescription = "Eliminar código SMS")
              }
            }
          }
        }
      }
    }
  }

  if (showCreate || editingRule != null) {
    val init = editingRule
    var name by remember { mutableStateOf(init?.name ?: "") }
    var trigger by remember { mutableStateOf(init?.trigger ?: AutomationTrigger.VISITA_DETECTADA) }
    var triggerParam by remember { mutableStateOf(init?.triggerParam ?: "") }
    var action by remember { mutableStateOf(init?.action ?: AutomationAction.REPRODUCIR_AUDIO) }
    var actionParam by remember { mutableStateOf(init?.actionParam ?: "") }
    var selectedClipId by remember { mutableStateOf(init?.audioClipId) }

    AlertDialog(
      onDismissRequest = {
        showCreate = false
        editingRule = null
      },
      title = { Text(if (init == null) "Nueva Automatización" else "Editar Automatización") },
      text = {
        Column(
          modifier = Modifier.verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre de la regla") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          Text("Condición (disparador):", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AutomationTrigger.entries.forEach { t ->
              FilterChip(selected = trigger == t, onClick = { trigger = t }, label = { Text(t.label) })
            }
          }
          OutlinedTextField(value = triggerParam, onValueChange = { triggerParam = it }, label = { Text("Parámetro de condición (ej: 22:00 o código)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          Text("Acción:", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AutomationAction.entries.forEach { a ->
              FilterChip(selected = action == a, onClick = { action = a }, label = { Text(a.label) })
            }
          }
          if (action == AutomationAction.REPRODUCIR_AUDIO && clips.isNotEmpty()) {
            Text("Audio humano a reproducir:", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              clips.filter { it.isHumanRecording }.take(6).forEach { c ->
                FilterChip(selected = selectedClipId == c.id, onClick = { selectedClipId = c.id }, label = { Text(c.title) })
              }
            }
          }
          OutlinedTextField(value = actionParam, onValueChange = { actionParam = it }, label = { Text("Detalle / Texto del aviso") }, modifier = Modifier.fillMaxWidth())
        }
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.saveAutomation(init?.id ?: 0L, name, trigger, triggerParam, action, actionParam, selectedClipId)
            showCreate = false
            editingRule = null
          },
          enabled = name.isNotBlank()
        ) { Text("Guardar") }
      },
      dismissButton = {
        TextButton(onClick = {
          showCreate = false
          editingRule = null
        }) { Text("Cancelar") }
      }
    )
  }

  if (showAddSmsRule) {
    var ruleCode by remember { mutableStateOf("ABRIR1") }
    var ruleTitle by remember { mutableStateOf("") }
    var ruleAction by remember { mutableStateOf(SmsActionType.PLAY_SITUATION_AUDIO) }
    var rulePayload by remember { mutableStateOf("") }
    var ruleClipId by remember { mutableStateOf<Long?>(null) }
    var ruleRequireAuth by remember { mutableStateOf(true) }

    AlertDialog(
      onDismissRequest = { showAddSmsRule = false },
      title = { Text("Nuevo Código SMS") },
      text = {
        Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = ruleCode, onValueChange = { ruleCode = it }, label = { Text("Código clave (ej: ESPERA)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = ruleTitle, onValueChange = { ruleTitle = it }, label = { Text("Nombre de la acción") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          OutlinedTextField(value = rulePayload, onValueChange = { rulePayload = it }, label = { Text("Mensaje o detalle") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SmsActionType.entries.forEach { act ->
              FilterChip(selected = ruleAction == act, onClick = { ruleAction = act }, label = { Text(act.label) })
            }
          }
          if (ruleAction == SmsActionType.PLAY_SITUATION_AUDIO && clips.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              clips.filter { it.isHumanRecording }.take(6).forEach { clip ->
                FilterChip(selected = ruleClipId == clip.id, onClick = { ruleClipId = clip.id }, label = { Text(clip.title) })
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
            showAddSmsRule = false
          },
          enabled = ruleCode.isNotBlank() && ruleTitle.isNotBlank()
        ) { Text("Guardar") }
      },
      dismissButton = { TextButton(onClick = { showAddSmsRule = false }) { Text("Cancelar") } }
    )
  }
}
