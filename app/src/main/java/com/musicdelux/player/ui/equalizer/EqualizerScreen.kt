package com.musicdelux.player.ui.equalizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.horizontalScroll
import kotlin.math.roundToInt
import com.musicdelux.player.ui.theme.Md
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicdelux.player.playback.AudioEffectsManager
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.components.LocalActions
import com.musicdelux.player.ui.components.SimpleTopBar
import com.musicdelux.player.ui.theme.Palette

@Composable
fun EqualizerScreen() {
    val fx = LocalContainer.current.effects
    val actions = LocalActions.current
    val info by fx.info.collectAsStateWithLifecycle()
    val enabled by fx.enabled.collectAsStateWithLifecycle()
    val gains by fx.gains.collectAsStateWithLifecycle()
    val mode by fx.bandMode.collectAsStateWithLifecycle()
    val preset by fx.presetKey.collectAsStateWithLifecycle()
    val bass by fx.bassStrength.collectAsStateWithLifecycle()
    val virt by fx.virtualizerStrength.collectAsStateWithLifecycle()
    val reverb by fx.reverbPreset.collectAsStateWithLifecycle()
    val loud by fx.loudnessGain.collectAsStateWithLifecycle()
    val freqs = AudioEffectsManager.freqsFor(mode)

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        SimpleTopBar("Ecualizador", onBack = actions.back) {
            Switch(
                checked = enabled, onCheckedChange = fx::setEnabled,
                colors = SwitchDefaults.colors(checkedTrackColor = Palette.Accent, checkedThumbColor = Color.White),
                modifier = Modifier.padding(end = 12.dp),
            )
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            val c = com.musicdelux.player.ui.LocalContainer.current
            val byGenre by c.prefs.eqByGenre.collectAsStateWithLifecycle()
            val auto by fx.autoPreset.collectAsStateWithLifecycle()
            Row(
                Modifier.fillMaxWidth().clickable { c.prefs.setEqByGenre(!byGenre); fx.refreshGenre() }.padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Automático por género", style = MaterialTheme.typography.titleSmall)
                    Text(
                        when {
                            !byGenre -> "Cada canción usa el preset de su género (rock, pop, reguetón…)"
                            auto != null -> "Ahora: ${AudioEffectsManager.PRESETS.firstOrNull { it.key == auto }?.name} · toca un preset para cambiarlo en esta canción"
                            else -> "Esta canción usa tu ajuste (su género no tiene preset)"
                        },
                        fontSize = 12.sp, color = Palette.TextSecondary,
                    )
                }
                Switch(
                    checked = byGenre, onCheckedChange = { c.prefs.setEqByGenre(it); fx.refreshGenre() },
                    colors = SwitchDefaults.colors(checkedTrackColor = Palette.Accent, checkedThumbColor = Color.White),
                )
            }
            // Presets en dos filas deslizables, como en el reproductor original.
            val all = listOf(AudioEffectsManager.CUSTOM to "Personalizado") + AudioEffectsManager.PRESETS.map { it.key to it.name }
            val half = (all.size + 1) / 2
            listOf(all.take(half), all.drop(half)).forEach { row ->
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 4.dp),
                ) {
                    items(row.size) { idx ->
                        val (key, name) = row[idx]
                        val selected = preset == key
                        Text(
                            name,
                            Modifier.clip(RoundedCornerShape(50))
                                .background(if (selected) Palette.TextPrimary else Palette.TextPrimary.copy(alpha = 0.08f))
                                .clickable(enabled = enabled) { fx.usePreset(key) }
                                .padding(horizontal = 18.dp, vertical = 9.dp),
                            color = if (selected) Palette.Background else Palette.TextPrimary.copy(alpha = if (enabled) 0.85f else 0.4f),
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }

            // Bandas: eje -15..15 dB a la izquierda; con 10 bandas se ven 5 y el resto se desliza.
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 16.dp)) {
                Column(
                    Modifier.width(34.dp).height(BAND_HEIGHT + 22.dp).padding(top = 22.dp, bottom = 0.dp),
                    verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    listOf("15", "0", "-15").forEach { Text(it, fontSize = 13.sp, color = Palette.TextPrimary) }
                }
                BoxWithConstraints(Modifier.weight(1f)) {
                    val colW = maxWidth / 5
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        gains.forEachIndexed { b, level ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(colW)) {
                                Text("%.1f".format(level / 100f), fontSize = 12.sp, color = Palette.TextSecondary, modifier = Modifier.height(22.dp))
                                BandSlider(
                                    value = (level - AudioEffectsManager.MIN_LEVEL).toFloat() /
                                        (AudioEffectsManager.MAX_LEVEL - AudioEffectsManager.MIN_LEVEL),
                                    enabled = enabled,
                                    modifier = Modifier.width(40.dp).height(BAND_HEIGHT),
                                ) { f ->
                                    // Pasos de 0.5 dB
                                    val raw = AudioEffectsManager.MIN_LEVEL + f * (AudioEffectsManager.MAX_LEVEL - AudioEffectsManager.MIN_LEVEL)
                                    fx.setBandLevel(b, (raw / 50f).roundToInt() * 50)
                                }
                                Text(freqLabel(freqs.getOrElse(b) { 0 }), fontSize = 12.sp, color = Palette.TextSecondary, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
            }

            // Selector 5 / 10 bandas
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(Palette.TextPrimary.copy(alpha = 0.06f)).padding(3.dp)
            ) {
                listOf(5, 10).forEach { m ->
                    val sel = mode == m
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(if (sel) Palette.TextPrimary.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable { fx.setBandMode(m) }.padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("$m Bandas", color = if (sel) Palette.TextPrimary else Palette.TextSecondary, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }

            // Reverberación
            var open by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Reverberación", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Box {
                    Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(enabled = enabled) { open = true }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(AudioEffectsManager.REVERB_NAMES[reverb.coerceIn(0, 6)], color = Palette.Accent, fontWeight = FontWeight.SemiBold)
                        Icon(Md.ArrowDropDown, null, tint = Palette.Accent)
                    }
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        AudioEffectsManager.REVERB_NAMES.forEachIndexed { idx, name ->
                            DropdownMenuItem(text = { Text(name) }, onClick = { fx.setReverb(idx); open = false })
                        }
                    }
                }
            }

            EffectSlider("Refuerzo de graves", bass, 0..1000, enabled && info.bassSupported, "%d%%".format(bass / 10), fx::setBass)
            EffectSlider("Virtualizador (sonido envolvente)", virt, 0..1000, enabled && info.virtualizerSupported, "%d%%".format(virt / 10), fx::setVirtualizer)
            EffectSlider("Amplificador de volumen", loud, 0..1500, enabled, "+%.1f dB".format(loud / 100f), fx::setLoudness)

            TextButton(onClick = fx::resetBands, enabled = enabled, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text("Restablecer (Plano)", color = Palette.Accent)
            }
            Text(
                "Los efectos usan el procesador de audio de tu teléfono; algunos modelos no admiten todos.",
                style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary, modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }
}

private val BAND_HEIGHT = 250.dp

private fun freqLabel(hz: Int): String =
    if (hz >= 1000) (if (hz % 1000 == 0) "${hz / 1000}kHz" else "%.1fkHz".format(hz / 1000f)) else "${hz}Hz"

@Composable
private fun EffectSlider(label: String, value: Int, range: IntRange, enabled: Boolean, valueText: String, onChange: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(valueText, color = Palette.Accent, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.toFloat(), onValueChange = { onChange(it.toInt()) }, enabled = enabled,
            valueRange = range.first.toFloat()..range.last.toFloat(),
            colors = SliderDefaults.colors(thumbColor = Palette.Accent, activeTrackColor = Palette.Accent),
        )
    }
}

/** Deslizador vertical para cada banda del ecualizador (0 = abajo, 1 = arriba). */
@Composable
private fun BandSlider(value: Float, enabled: Boolean, modifier: Modifier, onChange: (Float) -> Unit) {
    val change by rememberUpdatedState(onChange)
    val on by rememberUpdatedState(enabled)
    Canvas(
        modifier
            .pointerInput(Unit) {
                val pad = 12.dp.toPx()
                fun f(y: Float) = (1f - (y - pad) / (size.height - 2 * pad)).coerceIn(0f, 1f)
                detectTapGestures { if (on) change(f(it.y)) }
            }
            .pointerInput(Unit) {
                val pad = 12.dp.toPx()
                fun f(y: Float) = (1f - (y - pad) / (size.height - 2 * pad)).coerceIn(0f, 1f)
                detectVerticalDragGestures { c, _ -> if (on) { c.consume(); change(f(c.position.y)) } }
            }
    ) {
        val pad = 12.dp.toPx()
        val x = size.width / 2
        val h = size.height - 2 * pad
        val y = pad + (1 - value) * h
        val accent = if (enabled) Palette.Accent else Color.Gray
        // Pista fina; el relleno sube desde abajo hasta el control, como en el original.
        drawLine(Palette.TextPrimary.copy(alpha = 0.14f), Offset(x, pad), Offset(x, size.height - pad), 3.dp.toPx(), StrokeCap.Round)
        drawLine(accent, Offset(x, size.height - pad), Offset(x, y), 3.dp.toPx(), StrokeCap.Round)
        drawCircle(Palette.TextPrimary, 9.dp.toPx(), Offset(x, y))
    }
}
