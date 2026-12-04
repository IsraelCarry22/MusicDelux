package com.musicdelux.player.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicdelux.player.lyrics.LyricLine
import com.musicdelux.player.lyrics.Lyrics
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.components.ArtworkImage
import com.musicdelux.player.ui.theme.Md
import com.musicdelux.player.ui.theme.Palette

/**
 * Modo karaoke: la línea actual en grande y la letra se va "pintando" mientras se canta.
 * Si la letra trae tiempos por palabra (LRC mejorado), el color avanza palabra por palabra.
 */
@Composable
fun KaraokeScreen(onClose: () -> Unit) {
    val c = LocalContainer.current
    val song by c.player.currentSong.collectAsStateWithLifecycle()
    val playing by c.player.isPlaying.collectAsStateWithLifecycle()
    val s = song ?: run { LaunchedEffect(Unit) { onClose() }; return }
    var lyrics by remember(s.id) { mutableStateOf<Lyrics?>(null) }
    var loaded by remember(s.id) { mutableStateOf(false) }
    LaunchedEffect(s.id) { lyrics = c.lyrics.load(s); loaded = true }
    BackHandler(onBack = onClose)

    // Mantener la pantalla encendida.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // Posición fluida: se interpola entre lecturas del reproductor.
    var position by remember { mutableLongStateOf(0L) }
    LaunchedEffect(playing, s.id) {
        var base = c.player.currentPosition()
        var baseFrame = -1L
        var sinceSync = 0L
        while (true) {
            withFrameMillis { t ->
                if (baseFrame < 0) baseFrame = t
                if (t - baseFrame - sinceSync > 500 || !playing) {
                    base = c.player.currentPosition(); sinceSync = t - baseFrame
                }
                position = if (playing) base + (t - baseFrame - sinceSync) else base
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        ArtworkImage(s, Modifier.fillMaxSize().blur(60.dp), RoundedCornerShape(0.dp))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.85f)))))
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtworkImage(s, Modifier.size(44.dp), RoundedCornerShape(8.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(s.displayArtist, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, maxLines = 1)
                }
                IconButton(onClick = c.player::togglePlay) { Icon(if (playing) Md.Pause else Md.PlayArrow, "Reproducir", tint = Color.White) }
                IconButton(onClick = onClose) { Icon(Md.Close, "Cerrar", tint = Color.White) }
            }
            val l = lyrics
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                when {
                    !loaded -> Unit
                    l == null || !l.synced -> Text(
                        "El karaoke necesita una letra sincronizada (.lrc).\nImpórtala o pégala desde Letras.",
                        color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.Center, fontSize = 18.sp,
                    )
                    else -> KaraokeLines(l.lines, position + c.lyrics.offset(s.id))
                }
            }
        }
    }
}

@Composable
private fun KaraokeLines(lines: List<LyricLine>, position: Long) {
    val idx = lines.indexOfLast { it.timeMs <= position + 150 }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(
            lines.getOrNull(idx - 1)?.text.orEmpty(), color = Color.White.copy(alpha = 0.3f), fontSize = 20.sp,
            textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 18.dp),
        )
        AnimatedContent(
            idx,
            transitionSpec = { (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut()) },
            label = "karaoke",
        ) { i ->
            val line = lines.getOrNull(i)
            if (line == null) {
                Text("♪", color = Color.White, fontSize = 40.sp)
            } else {
                val end = lines.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 5000)
                val progress = progressOf(line, end, position)
                val text = line.text.ifBlank { "♪ ♪ ♪" }
                val cut = (text.length * progress).toInt().coerceIn(0, text.length)
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = Palette.Accent)) { append(text.substring(0, cut)) }
                        withStyle(SpanStyle(color = Color.White)) { append(text.substring(cut)) }
                    },
                    fontSize = 34.sp, lineHeight = 42.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        for (k in 1..2) {
            Text(
                lines.getOrNull(idx + k)?.text.orEmpty(), color = Color.White.copy(alpha = if (k == 1) 0.55f else 0.3f),
                fontSize = 20.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 6.dp),
            )
        }
    }
}

/** Fracción cantada de la línea (0..1). */
private fun progressOf(line: LyricLine, end: Long, pos: Long): Float {
    val words = line.words
    if (words.isNullOrEmpty()) {
        // Sin tiempos por palabra: se reparte la duración de la línea (dejando un respiro al final).
        val span = ((end - line.timeMs) * 0.85f).coerceAtLeast(500f)
        return ((pos - line.timeMs) / span).coerceIn(0f, 1f)
    }
    val total = words.sumOf { it.text.length }.coerceAtLeast(1)
    var done = 0
    for ((i, w) in words.withIndex()) {
        val wEnd = words.getOrNull(i + 1)?.timeMs ?: end
        if (pos >= wEnd) { done += w.text.length; continue }
        if (pos >= w.timeMs) {
            val f = ((pos - w.timeMs).toFloat() / (wEnd - w.timeMs).coerceAtLeast(1)).coerceIn(0f, 1f)
            done += (w.text.length * f).toInt()
        }
        break
    }
    return done / total.toFloat()
}
