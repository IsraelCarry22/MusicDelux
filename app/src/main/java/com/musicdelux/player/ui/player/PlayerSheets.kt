package com.musicdelux.player.ui.player

import com.musicdelux.player.ui.theme.Md
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.components.ArtworkImage
import com.musicdelux.player.ui.formatTime
import com.musicdelux.player.ui.formatTotal
import com.musicdelux.player.ui.songsLabel
import com.musicdelux.player.ui.theme.Palette
import kotlinx.coroutines.delay
import android.content.Intent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalContext
import com.musicdelux.player.data.Song
import com.musicdelux.player.ui.Routes
import com.musicdelux.player.ui.components.LocalActions
import com.musicdelux.player.ui.components.MenuItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(onDismiss: () -> Unit) {
    val p = LocalContainer.current.player
    val queue by p.queue.collectAsStateWithLifecycle()
    val index by p.currentIndex.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) { listState.scrollToItem(index.coerceAtLeast(0)) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Palette.Surface) {
        Column(Modifier.fillMaxHeight(0.85f).navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Cola de reproducción", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${songsLabel(queue.size)} · ${formatTotal(queue.drop(index + 1).sumOf { it.duration })} restantes",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(state = listState) {
                itemsIndexed(queue, key = { i, s -> "$i-${s.id}" }) { i, s ->
                    val current = i == index
                    Row(
                        Modifier.fillMaxWidth()
                            .background(if (current) Palette.Accent.copy(alpha = 0.12f) else Palette.Surface)
                            .clickable { p.skipToQueueIndex(i) }
                            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ArtworkImage(s, Modifier.size(44.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall,
                                color = if (current) Palette.Accent else Palette.TextPrimary)
                            Text("${s.displayArtist} · ${formatTime(s.duration)}", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                                color = Palette.TextSecondary)
                        }
                        if (current) Icon(Md.GraphicEq, null, tint = Palette.Accent, modifier = Modifier.padding(horizontal = 8.dp))
                        else {
                            IconButton(enabled = i > 0, onClick = { p.moveQueueItem(i, i - 1) }) { Icon(Md.KeyboardArrowUp, "Subir") }
                            IconButton(enabled = i < queue.lastIndex, onClick = { p.moveQueueItem(i, i + 1) }) { Icon(Md.KeyboardArrowDown, "Bajar") }
                            IconButton(onClick = { p.removeFromQueue(i) }) { Icon(Md.Close, "Quitar", tint = Palette.TextSecondary) }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheet(onDismiss: () -> Unit) {
    val timer = LocalContainer.current.sleepTimer
    val endsAt by timer.endsAt.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(endsAt) { while (endsAt != null) { now = System.currentTimeMillis(); delay(1000) } }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Palette.Surface) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Temporizador de apagado", style = MaterialTheme.typography.titleLarge)
            Text(
                endsAt?.let { "La música se detendrá en ${formatTime(it - now)} (con desvanecimiento suave)" }
                    ?: "Detén la música automáticamente después de un tiempo.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(16.dp))
            listOf(5, 10, 15, 30, 45, 60, 90, 120).chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { m ->
                        Text(
                            "$m min",
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Palette.SurfaceHigh)
                                .clickable { timer.start(m); onDismiss() }.padding(vertical = 14.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
            if (endsAt != null) {
                TextButton(onClick = { timer.cancel(); onDismiss() }, modifier = Modifier.align(Alignment.End)) {
                    Text("Cancelar temporizador", color = Palette.AccentDeep)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeedSheet(onDismiss: () -> Unit) {
    val p = LocalContainer.current.player
    val params by p.playbackParameters.collectAsStateWithLifecycle()
    var speed by remember { mutableFloatStateOf(params.speed) }
    var pitch by remember { mutableFloatStateOf(params.pitch) }
    val colors = SliderDefaults.colors(thumbColor = Palette.Accent, activeTrackColor = Palette.Accent)

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Palette.Surface) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text("Velocidad y tono", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            Text("Velocidad: %.2fx".format(speed), style = MaterialTheme.typography.titleMedium)
            Slider(speed, { speed = (it * 20).toInt() / 20f; p.setPlaybackParameters(speed, pitch) }, valueRange = 0.5f..2f, colors = colors)
            Text("Tono: %.2fx".format(pitch), style = MaterialTheme.typography.titleMedium)
            Slider(pitch, { pitch = (it * 20).toInt() / 20f; p.setPlaybackParameters(speed, pitch) }, valueRange = 0.5f..2f, colors = colors)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { speed = 1f; pitch = 1f; p.setPlaybackParameters(1f, 1f) }) { Text("Restablecer") }
                TextButton(onClick = { pitch = speed; p.setPlaybackParameters(speed, speed) }) { Text("Tono = velocidad (efecto vinilo)") }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

