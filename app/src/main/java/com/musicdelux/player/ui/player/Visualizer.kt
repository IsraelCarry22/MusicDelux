package com.musicdelux.player.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicdelux.player.playback.AudioSpectrum
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
private fun rememberSpectrum(): FloatArray {
    DisposableEffect(Unit) {
        AudioSpectrum.watchers++
        onDispose { AudioSpectrum.watchers-- }
    }
    val bands by AudioSpectrum.bands.collectAsStateWithLifecycle()
    return bands
}

/** Barras que reaccionan a la música (debajo de la portada). */
@Composable
fun BarVisualizer(color: Color, modifier: Modifier = Modifier) {
    val bands = rememberSpectrum()
    Canvas(modifier) {
        val n = bands.size
        val gap = size.width / n * 0.35f
        val w = size.width / n - gap
        for (i in 0 until n) {
            val h = (bands[i] * size.height).coerceAtLeast(w)
            drawRoundRect(
                color.copy(alpha = 0.35f + 0.6f * bands[i]),
                topLeft = Offset(i * (w + gap) + gap / 2, (size.height - h) / 2),
                size = Size(w, h), cornerRadius = CornerRadius(w / 2, w / 2),
            )
        }
    }
}

/** Rayos alrededor del vinilo. */
@Composable
fun RadialVisualizer(color: Color, modifier: Modifier = Modifier) {
    val bands = rememberSpectrum()
    Canvas(modifier) {
        val r = min(size.width, size.height) / 2 * 0.9f
        val c = Offset(size.width / 2, size.height / 2)
        val n = bands.size * 2
        for (i in 0 until n) {
            val v = bands[if (i < bands.size) i else n - 1 - i] // simétrico
            val a = (i.toFloat() / n) * 2 * Math.PI - Math.PI / 2
            val len = 4f + v * r * 0.12f
            val dir = Offset(cos(a).toFloat(), sin(a).toFloat())
            drawLine(
                color.copy(alpha = 0.3f + 0.6f * v),
                c + dir * (r + 4f), c + dir * (r + 4f + len),
                strokeWidth = 5f, cap = StrokeCap.Round,
            )
        }
    }
}
