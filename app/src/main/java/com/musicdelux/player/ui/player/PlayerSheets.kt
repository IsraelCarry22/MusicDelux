package com.musicdelux.player.ui.player

import com.musicdelux.player.ui.theme.Md
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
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

/** Elemento de la cola con una clave estable (la misma canción puede estar dos veces). */
private data class QueueEntry(val key: String, val song: Song)

private fun entriesOf(queue: List<Song>): List<QueueEntry> {
    val seen = HashMap<Long, Int>()
    return queue.map { s -> val n = seen.merge(s.id, 1, Int::plus)!!; QueueEntry("${s.id}#$n", s) }
}

/**
 * Cola de reproducción. Para mover una canción se arrastra (desde las rayitas, o manteniendo
 * pulsada la fila) hasta la posición deseada; la lista se desplaza sola al llegar a los bordes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(onDismiss: () -> Unit) {
    val p = LocalContainer.current.player
    val queue by p.queue.collectAsStateWithLifecycle()
    val index by p.currentIndex.collectAsStateWithLifecycle()
    val shuffle by p.shuffle.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) { listState.scrollToItem((index - 1).coerceAtLeast(0)) }

    val serverEntries = remember(queue) { entriesOf(queue) }
    val currentKey = serverEntries.getOrNull(index)?.key
    var entries by remember { mutableStateOf(serverEntries) }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragFrom by remember { mutableIntStateOf(-1) }
    var dragDelta by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(serverEntries) { if (dragKey == null) entries = serverEntries }

    /** Si el centro de la fila arrastrada pasa sobre otra, intercambia posiciones. */
    fun checkSwap() {
        val key = dragKey ?: return
        val visible = listState.layoutInfo.visibleItemsInfo
        val cur = visible.firstOrNull { it.key == key } ?: return
        val middle = cur.offset + dragDelta + cur.size / 2f
        val target = visible.firstOrNull { it.key != key && middle >= it.offset && middle <= it.offset + it.size } ?: return
        entries = entries.toMutableList().apply { add(target.index, removeAt(cur.index)) }
        dragDelta += cur.offset - target.offset
    }

    fun endDrag() {
        val key = dragKey ?: return
        val to = entries.indexOfFirst { it.key == key }
        if (dragFrom >= 0 && to >= 0 && to != dragFrom) p.moveQueueItem(dragFrom, to)
        dragKey = null; dragDelta = 0f; dragFrom = -1
    }

    // Desplazamiento automático al arrastrar cerca de los bordes.
    LaunchedEffect(dragKey) {
        while (dragKey != null) {
            val info = listState.layoutInfo
            val cur = info.visibleItemsInfo.firstOrNull { it.key == dragKey }
            if (cur != null) {
                val top = cur.offset + dragDelta
                val bottom = top + cur.size
                val edge = cur.size * 0.6f
                val speed = when {
                    top < info.viewportStartOffset + edge -> -((info.viewportStartOffset + edge - top) / edge).coerceAtMost(1f) * 22f
                    bottom > info.viewportEndOffset - edge -> ((bottom - info.viewportEndOffset + edge) / edge).coerceAtMost(1f) * 22f
                    else -> 0f
                }
                if (speed != 0f) {
                    val moved = listState.scrollBy(speed)
                    dragDelta += moved
                    checkSwap()
                }
            }
            delay(16)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Palette.Surface,
    ) {
        Column(Modifier.fillMaxHeight(0.85f).navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Cola de reproducción", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${songsLabel(queue.size)} · ${formatTotal(queue.drop(index + 1).sumOf { it.duration })} restantes" +
                            if (shuffle) " · aleatorio" else "",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                IconButton(onClick = p::toggleShuffle) {
                    Icon(Md.Shuffle, "Aleatorio", tint = if (shuffle) Palette.Accent else Palette.TextSecondary)
                }
            }
            Text(
                "Arrastra desde el asa para moverla · desliza a un lado para quitarla",
                Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary,
            )
            LazyColumn(state = listState) {
                itemsIndexed(entries, key = { _, e -> e.key }) { i, e ->
                    val s = e.song
                    val current = e.key == currentKey
                    val dragged = e.key == dragKey
                    val elevation by animateDpAsState(if (dragged) 10.dp else 0.dp, label = "lift")
                    val dragModifier = Modifier.pointerInput(e.key) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { dragKey = e.key; dragFrom = entries.indexOfFirst { it.key == e.key }; dragDelta = 0f },
                            onDrag = { change, amount -> change.consume(); dragDelta += amount.y; checkSwap() },
                            onDragEnd = ::endDrag,
                            onDragCancel = ::endDrag,
                        )
                    }
                    // Desliza a un lado para quitarla de la cola (la que suena no se puede quitar).
                    val swipe = androidx.compose.material3.rememberSwipeToDismissBoxState(confirmValueChange = { v ->
                        if (v == androidx.compose.material3.SwipeToDismissBoxValue.Settled || current) false else {
                            val qi = serverEntries.indexOfFirst { it.key == e.key }
                            if (qi >= 0) {
                                entries = entries.filterNot { it.key == e.key }
                                p.removeFromQueue(qi)
                            }
                            true
                        }
                    })
                    androidx.compose.material3.SwipeToDismissBox(
                        swipe,
                        modifier = if (dragged) Modifier.zIndex(1f) else Modifier.animateItem(),
                        enableDismissFromStartToEnd = !current && dragKey == null,
                        enableDismissFromEndToStart = !current && dragKey == null,
                        backgroundContent = {
                            // La que suena no se puede quitar: no se muestra la opción.
                            if (current) return@SwipeToDismissBox
                            val toEnd = swipe.dismissDirection == androidx.compose.material3.SwipeToDismissBoxValue.StartToEnd
                            Row(
                                Modifier.fillMaxSize().background(Palette.Accent.copy(alpha = 0.85f)).padding(horizontal = 24.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = if (toEnd) Arrangement.Start else Arrangement.End,
                            ) {
                                Icon(Md.Delete, null, tint = androidx.compose.ui.graphics.Color.White)
                                Spacer(Modifier.width(8.dp))
                                Text("Quitar de la cola", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelLarge)
                            }
                        },
                    ) {
                    Row(
                        Modifier
                            .graphicsLayer { translationY = if (dragged) dragDelta else 0f }
                            .shadow(elevation, RoundedCornerShape(12.dp))
                            .fillMaxWidth()
                            .background(
                                when {
                                    dragged -> Palette.SurfaceHigh
                                    current -> Palette.Accent.copy(alpha = 0.16f).compositeOver(Palette.Surface)
                                    else -> Palette.Surface
                                }
                            )
                            .then(dragModifier)
                            .clickable { queue.indices.firstOrNull { serverEntries[it].key == e.key }?.let(p::skipToQueueIndex) }
                            .padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Asa de arrastre: aquí el arrastre empieza al instante.
                        Box(
                            Modifier.size(40.dp).pointerInput(e.key) {
                                detectDragGestures(
                                    onDragStart = { dragKey = e.key; dragFrom = entries.indexOfFirst { it.key == e.key }; dragDelta = 0f },
                                    onDrag = { change, amount -> change.consume(); dragDelta += amount.y; checkSwap() },
                                    onDragEnd = ::endDrag,
                                    onDragCancel = ::endDrag,
                                )
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Md.DragHandle, "Arrastrar para mover", tint = if (dragged) Palette.Accent else Palette.TextSecondary)
                        }
                        Spacer(Modifier.width(4.dp))
                        ArtworkImage(s, Modifier.size(44.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall,
                                color = Palette.TextPrimary, fontWeight = if (current) androidx.compose.ui.text.font.FontWeight.Bold else null)
                            Text("${s.displayArtist} · ${formatTime(s.duration)}", maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                                color = Palette.TextSecondary)
                        }
                        if (current) Icon(Md.GraphicEq, null, tint = Palette.Accent, modifier = Modifier.padding(horizontal = 6.dp))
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
    val container = LocalContainer.current
    val p = container.player
    val params by p.playbackParameters.collectAsStateWithLifecycle()
    val song by p.currentSong.collectAsStateWithLifecycle()
    var speed by remember { mutableFloatStateOf(params.speed) }
    var pitch by remember { mutableFloatStateOf(params.pitch) }
    var keep by remember(song?.id) { mutableStateOf(song?.let { container.songMemory.speedOf(it.id) } != null) }
    val colors = SliderDefaults.colors(thumbColor = Palette.Accent, activeTrackColor = Palette.Accent)
    // Si "Recordar para esta canción" está activo, cada cambio se guarda para ella.
    LaunchedEffect(speed, pitch, keep, song?.id) {
        val s = song ?: return@LaunchedEffect
        if (keep) container.songMemory.setSpeed(s.id, speed, pitch) else container.songMemory.clearSpeed(s.id)
    }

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
            song?.let { s ->
                Row(
                    Modifier.fillMaxWidth().clickable { keep = !keep }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Checkbox(keep, { keep = it },
                        colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = Palette.Accent))
                    Column {
                        Text("Recordar para esta canción")
                        Text(
                            if (container.songMemory.isLong(s.duration)) "\"${s.title}\" sonará siempre así · también se recuerda dónde te quedaste"
                            else "\"${s.title}\" sonará siempre así; las demás, a velocidad normal",
                            style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary, maxLines = 2,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

