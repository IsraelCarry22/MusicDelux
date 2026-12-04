package com.musicdelux.player.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import com.musicdelux.player.data.Song
import com.musicdelux.player.data.extractArtworkColor

private val Fallback = Color(0xFF3A2A4A)
private val colorCache = HashMap<String, Color>()

/** Color animado extraído de la portada de la canción. */
@Composable
fun rememberArtworkColor(song: Song?): State<Color> {
    val context = LocalContext.current
    val key = song?.let { "${it.id}:${it.editVersion}" }
    var target by remember { mutableStateOf(key?.let { colorCache[it] } ?: Fallback) }
    LaunchedEffect(key) {
        if (song == null || key == null) return@LaunchedEffect
        target = colorCache[key] ?: (extractArtworkColor(context, song.artwork)?.let { Color(it) } ?: Fallback)
            .also { colorCache[key] = it }
    }
    return animateColorAsState(target, tween(600), label = "artColor")
}

fun Color.darken(f: Float) = lerp(this, Color.Black, f)

/** Color de textos e iconos sobre el fondo del reproductor (blanco, o el del tema si el color es fijo). */
val LocalPlayerInk = androidx.compose.runtime.staticCompositionLocalOf { Color.White }
val PlayerInk: Color @Composable get() = LocalPlayerInk.current
