package com.musicdelux.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicdelux.player.data.Rule
import com.musicdelux.player.data.RuleField
import com.musicdelux.player.data.RuleOp
import com.musicdelux.player.data.RuleSort
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.Routes
import com.musicdelux.player.ui.songsLabel
import com.musicdelux.player.ui.theme.Md
import com.musicdelux.player.ui.theme.Palette
import kotlinx.coroutines.launch

/** Crear o editar una lista inteligente (se llena sola con reglas). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulePlaylistEditor(id: Long?, onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val scope = rememberCoroutineScope()
    val existing = remember(id) { id?.let { i -> c.repository.rulePlaylists.value.firstOrNull { it.id == i } } }

    var name by remember { mutableStateOf(existing?.name ?: "") }
    val rules = remember { mutableStateListOf<Rule>().apply { addAll(existing?.rules ?: listOf(Rule(RuleField.GENRE, RuleOp.CONTAINS, ""))) } }
    var matchAll by remember { mutableStateOf(existing?.matchAll ?: true) }
    var sort by remember { mutableStateOf(existing?.sort ?: RuleSort.TITLE) }
    var limit by remember { mutableStateOf(existing?.limit?.takeIf { it > 0 }?.toString() ?: "") }
    val preview = remember(rules.toList(), matchAll, sort, limit) {
        c.repository.previewRules(rules.toList(), matchAll, sort, limit.toIntOrNull() ?: 0)
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Palette.Accent, cursorColor = Palette.Accent, focusedLabelColor = Palette.Accent,
        unfocusedBorderColor = Palette.TextPrimary.copy(alpha = 0.2f),
    )

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color(0xFF26262A)) {
        Column(Modifier.navigationBarsPadding().imePadding().padding(horizontal = 20.dp)) {
            Text(if (existing == null) "Nueva lista inteligente" else "Editar lista inteligente", style = MaterialTheme.typography.headlineSmall)
            Text("Se actualiza sola cuando agregas o escuchas música.", style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary)

            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = 12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Incluir canciones que cumplan", modifier = Modifier.weight(1f))
                    Chooser(if (matchAll) "todas las reglas" else "alguna regla", listOf("todas las reglas", "alguna regla")) { matchAll = it == 0 }
                }
                rules.forEachIndexed { i, r ->
                    RuleRow(r, onChange = { rules[i] = it }, onRemove = { rules.removeAt(i) }, fieldColors = fieldColors)
                }
                TextButton(onClick = { rules += Rule(RuleField.ARTIST, RuleOp.CONTAINS, "") }) {
                    Icon(Md.Add, null, tint = Palette.Accent); Spacer(Modifier.width(6.dp)); Text("Agregar regla", color = Palette.Accent)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Ordenar por", modifier = Modifier.weight(1f))
                    Chooser(sort.label, RuleSort.entries.map { it.label }) { sort = RuleSort.entries[it] }
                }
                OutlinedTextField(
                    limit, { limit = it.filter(Char::isDigit).take(4) }, label = { Text("Máximo de canciones (vacío = sin límite)") },
                    singleLine = true, colors = fieldColors, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Coinciden: ${songsLabel(preview.size)}" + preview.take(3).joinToString(prefix = if (preview.isEmpty()) "" else " · ", separator = ", ") { it.title },
                    color = Palette.Accent, fontSize = 13.sp, maxLines = 2,
                )
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancelar") }
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        scope.launch {
                            val newId = c.repository.saveRulePlaylist(existing?.id, name, rules.filter { !it.needsValue || it.value.isNotBlank() }, matchAll, sort, limit.toIntOrNull() ?: 0)
                            actions.feedback(if (existing == null) "Lista inteligente creada" else "Lista actualizada", Md.Tune)
                            onDismiss()
                            if (existing == null) actions.navigate(Routes.rules(newId))
                        }
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Accent, contentColor = Color.White),
                ) { Text("Guardar", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun RuleRow(rule: Rule, onChange: (Rule) -> Unit, onRemove: () -> Unit, fieldColors: androidx.compose.material3.TextFieldColors) {
    Column(
        Modifier.padding(vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(Palette.TextPrimary.copy(alpha = 0.05f)).padding(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Chooser(rule.field.label, RuleField.entries.map { it.label }) { i ->
                val f = RuleField.entries[i]
                val ops = RuleOp.forKind(f.kind)
                onChange(Rule(f, if (rule.op in ops) rule.op else ops.first(), if (f.kind == rule.field.kind) rule.value else ""))
            }
            Spacer(Modifier.width(6.dp))
            Chooser(rule.op.label, RuleOp.forKind(rule.field.kind).map { it.label }) { i ->
                onChange(rule.copy(op = RuleOp.forKind(rule.field.kind)[i]))
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onRemove) { Icon(Md.Close, "Quitar regla", tint = Palette.TextSecondary) }
        }
        if (rule.needsValue) {
            val numeric = rule.field.kind != RuleField.Kind.TEXT
            OutlinedTextField(
                rule.value, { onChange(rule.copy(value = if (numeric) it.filter { ch -> ch.isDigit() || ch == '.' } else it)) },
                placeholder = {
                    Text(
                        when (rule.field.kind) {
                            RuleField.Kind.DAYS -> "Días (p. ej. 30)"
                            RuleField.Kind.NUMBER -> if (rule.field == RuleField.YEAR) "Año (p. ej. 2000)" else "Número"
                            else -> "Texto (p. ej. rock)"
                        }
                    )
                },
                singleLine = true, colors = fieldColors,
                keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Selector compacto con menú desplegable. */
@Composable
fun Chooser(label: String, options: List<String>, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(Palette.Accent.copy(alpha = 0.14f)).clickable { open = true }
                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, color = Palette.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Icon(Md.ArrowDropDown, null, tint = Palette.Accent)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { i, o -> DropdownMenuItem(text = { Text(o) }, onClick = { open = false; onPick(i) }) }
        }
    }
}
