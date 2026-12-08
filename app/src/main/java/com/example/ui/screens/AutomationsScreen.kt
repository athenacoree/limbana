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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.example.ui.LibiamaViewModel
import com.example.ui.components.ContextMenuAction
import com.example.ui.components.GelFloatingButton
import com.example.ui.components.GelPanel
import com.example.ui.components.ThreeDotActionMenu

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutomationsScreen(viewModel: LibiamaViewModel) {
  val rules by viewModel.automations.collectAsStateWithLifecycle()
  val clips by viewModel.audioClips.collectAsStateWithLifecycle()

  var showCreate by remember { mutableStateOf(false) }
  var editingRule by remember { mutableStateOf<AutomationRuleEntity?>(null) }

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
          Text("Automatizaciones", style = MaterialTheme.typography.headlineSmall)
          Text("Reglas locales para modos del hogar, horarios, visitas y respuesta", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            "Crea reglas para Modo Nocturno, Modo Ausente, Modo En Casa, Horarios, Visita Detectada o Persona No Responde.",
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
              Text("Si: ${rule.trigger.label}${if (rule.triggerParam.isNotBlank()) " (${rule.triggerParam})" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
          Text("Condición:", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AutomationTrigger.entries.forEach { t ->
              FilterChip(selected = trigger == t, onClick = { trigger = t }, label = { Text(t.label) })
            }
          }
          OutlinedTextField(value = triggerParam, onValueChange = { triggerParam = it }, label = { Text("Parámetro de condición (ej: 22:00)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
          Text("Acción:", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            AutomationAction.entries.forEach { a ->
              FilterChip(selected = action == a, onClick = { action = a }, label = { Text(a.label) })
            }
          }
          if (action == AutomationAction.REPRODUCIR_AUDIO && clips.isNotEmpty()) {
            Text("Audio grabado a reproducir:", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              clips.take(5).forEach { c ->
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
}
