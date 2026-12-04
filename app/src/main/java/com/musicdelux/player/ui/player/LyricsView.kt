package com.musicdelux.player.ui.player

import com.musicdelux.player.ui.theme.Md
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicdelux.player.data.Song
import com.musicdelux.player.lyrics.Lyrics
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.components.SoftButton
import com.musicdelux.player.ui.components.TextInputDialog
import kotlinx.coroutines.launch

@Composable
fun LyricsView(song: Song, position: Long, modifier: Modifier = Modifier) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var lyrics by remember(song.id) { mutableStateOf<Lyrics?>(null) }
    var loaded by remember(song.id) { mutableStateOf(false) }
    var pasting by remember { mutableStateOf(false) }
    val actions = com.musicdelux.player.ui.components.LocalActions.current
    val lyricsVersion by c.lyrics.version.collectAsState()

    var searching by remember(song.id) { mutableStateOf(false) }
    LaunchedEffect(song.id, lyricsVersion) {
        lyrics = c.lyrics.load(song)
        loaded = true
        // Sin letra en el teléfono: se busca en LRCLIB (si hay red y la opción está activa).
        if (lyrics == null && c.lyrics.canFetch(song)) {
            searching = true
            lyrics = c.lyrics.fetchOnline(song) ?: c.lyrics.load(song)
            searching = false
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { lyrics = c.lyrics.importFrom(song, uri) }
    }

    Box(modifier) {
        val l = lyrics
        when {
            !loaded -> Unit
            searching && l == null -> Column(
                Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                androidx.compose.material3.CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
                Spacer(Modifier.height(12.dp))
                Text("Buscando la letra en línea…", color = Color.White.copy(alpha = 0.8f))
            }
            l == null -> Column(
                Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Md.Lyrics, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(8.dp))
                Text("No hay letra para esta canción", color = Color.White, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Importa un archivo .lrc/.txt o pega la letra. Se guarda en el teléfono.",
                    color = Color.White.copy(alpha = 0.7f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SoftButton("Importar", icon = Md.FileOpen) { picker.launch(arrayOf("*/*")) }
                    SoftButton("Pegar", icon = Md.ContentPaste) { pasting = true }
                }
                Spacer(Modifier.height(10.dp))
                SoftButton("Buscar en la web", icon = Md.Language) {
                    actions.openWeb(com.musicdelux.player.ui.web.WebRequest.lyrics(song))
                }
            }
            else -> SyncedLyrics(song, l, position, onSeek = c.player::seekTo, onDelete = {
                scope.launch { c.lyrics.delete(song); lyrics = c.lyrics.load(song) }
            })
        }
    }

    if (pasting) {
        TextInputDialog("Pegar letra (texto o formato LRC)", "", "Guardar", onDismiss = { pasting = false }, singleLine = false) { text ->
            scope.launch { lyrics = c.lyrics.save(song, text) }
            pasting = false
        }
    }
}

@Composable
private fun SyncedLyrics(song: Song, lyrics: Lyrics, position: Long, onSeek: (Long) -> Unit, onDelete: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val actions = com.musicdelux.player.ui.components.LocalActions.current
    val state = rememberLazyListState()
    val offsetVersion by c.lyrics.offsetVersion.collectAsState()
    val offset = remember(song.id, offsetVersion) { c.lyrics.offset(song.id) }
    val active = if (lyrics.synced) lyrics.lines.indexOfLast { it.timeMs <= position + offset + 250 } else -1
    // Traducción (se guarda en el teléfono la primera vez).
    var translation by remember(song.id, lyrics) { mutableStateOf<List<String>?>(null) }
    var showTranslation by remember(song.id) { mutableStateOf(false) }
    var translating by remember { mutableStateOf(false) }
    LaunchedEffect(song.id, lyrics) {
        translation = c.lyrics.savedTranslation(song)?.takeIf { it.size == lyrics.lines.size }
    }

    LaunchedEffect(active) {
        if (active >= 0 && !state.isScrollInProgress) state.animateScrollToItem((active - 2).coerceAtLeast(0))
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = state, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 24.dp, bottom = 64.dp)) {
            itemsIndexed(lyrics.lines) { i, line ->
                val isActive = i == active
                val color by animateColorAsState(
                    when {
                        !lyrics.synced -> Color.White.copy(alpha = 0.9f)
                        isActive -> Color.White
                        else -> Color.White.copy(alpha = 0.38f)
                    }, label = "lyric",
                )
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = lyrics.synced) { onSeek((line.timeMs - offset).coerceAtLeast(0)) }
                        .padding(vertical = if (lyrics.synced) 10.dp else 3.dp),
                ) {
                    Text(
                        line.text.ifBlank { "♪" },
                        color = color,
                        fontSize = if (lyrics.synced) 24.sp else 18.sp,
                        lineHeight = if (lyrics.synced) 30.sp else 26.sp,
                        fontWeight = if (lyrics.synced) FontWeight.Bold else FontWeight.Medium,
                    )
                    val tr = translation?.getOrNull(i)
                    if (showTranslation && !tr.isNullOrBlank() && tr != line.text) {
                        Text(tr, color = color.copy(alpha = color.alpha * 0.75f), fontSize = if (lyrics.synced) 16.sp else 14.sp,
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
            item {
                Text(
                    "Fuente: ${lyrics.source}", color = Color.White.copy(alpha = 0.4f),
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 24.dp),
                )
            }
        }
        if (lyrics.synced) {
            val actions = com.musicdelux.player.ui.components.LocalActions.current
            IconButton(onClick = actions.openKaraoke, modifier = Modifier.align(Alignment.TopStart)) {
                Icon(Md.Headphones, "Modo karaoke", tint = Color.White.copy(alpha = 0.75f))
            }
        }
        // Barra inferior: traducir y ajustar la sincronía.
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            LyricChip(if (translating) "Traduciendo…" else if (showTranslation) "Ocultar traducción" else "Traducir", showTranslation) {
                if (translating) return@LyricChip
                if (translation != null) { showTranslation = !showTranslation; return@LyricChip }
                translating = true
                scope.launch {
                    translation = c.lyrics.translate(song, lyrics.lines.map { it.text })
                    translating = false
                    if (translation != null) showTranslation = true
                    else actions.feedback("No se pudo traducir (sin conexión o se acabó el cupo diario)", Md.Error)
                }
            }
            if (lyrics.synced) {
                Spacer(Modifier.width(8.dp))
                LyricChip("−0.5 s", false) { c.lyrics.setOffset(song.id, offset - 500) }
                Text(
                    if (offset == 0L) "Sincronía" else "%+.1f s".format(offset / 1000f),
                    color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 6.dp).clickable { c.lyrics.setOffset(song.id, 0) },
                )
                LyricChip("+0.5 s", false) { c.lyrics.setOffset(song.id, offset + 500) }
            }
        }
        if (lyrics.source.contains("en la app")) {
            IconButton(onClick = onDelete, modifier = Modifier.align(Alignment.TopEnd)) {
                Icon(Md.Delete, "Borrar letra guardada", tint = Color.White.copy(alpha = 0.6f))
            }
        }
    }
}

@Composable
private fun LyricChip(text: String, active: Boolean, onClick: () -> Unit) {
    Text(
        text,
        Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50))
            .background(if (active) Color.White.copy(alpha = 0.3f) else Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
    )
}
