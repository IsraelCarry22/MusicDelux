package com.musicdelux.player.ui.player

import com.musicdelux.player.ui.theme.Md
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.components.ArtworkImage
import com.musicdelux.player.ui.components.marquee

@Composable
fun MiniPlayer(onOpen: () -> Unit) {
    val c = LocalContainer.current
    val p = c.player
    val song by p.currentSong.collectAsStateWithLifecycle()
    val playing by p.isPlaying.collectAsStateWithLifecycle()
    val duration by p.duration.collectAsStateWithLifecycle()
    val pos by p.position.collectAsStateWithLifecycle(0L)
    val solid by c.prefs.solidPlayer.collectAsStateWithLifecycle()
    val color by rememberArtworkColor(if (solid) null else song)
    val s = song ?: return
    var dragX by remember { mutableFloatStateOf(0f) }

    androidx.compose.runtime.CompositionLocalProvider(LocalPlayerInk provides if (solid) com.musicdelux.player.ui.theme.Palette.TextPrimary else Color.White) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (solid) com.musicdelux.player.ui.theme.Palette.SurfaceHigh else color.darken(0.25f))
            .clickable(onClick = onOpen)
            .pointerInput(Unit) {
                // Desliza a los lados para cambiar de canción.
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (dragX < -120) p.next() else if (dragX > 120) p.previous()
                        dragX = 0f
                    },
                    onHorizontalDrag = { _, d -> dragX += d },
                )
            }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkImage(s, Modifier.size(52.dp), RoundedCornerShape(12.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.title, style = MaterialTheme.typography.titleMedium, color = PlayerInk, maxLines = 1, modifier = Modifier.marquee())
            Text(s.displayArtist, style = MaterialTheme.typography.bodyMedium, color = PlayerInk.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                progress = { if (duration > 0) (pos.toFloat() / duration).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.size(46.dp), color = PlayerInk, trackColor = PlayerInk.copy(alpha = 0.2f), strokeWidth = 2.5.dp,
            )
            IconButton(onClick = p::togglePlay) {
                Icon(if (playing) Md.Pause else Md.PlayArrow, "Reproducir/Pausa", tint = PlayerInk)
            }
        }
        IconButton(onClick = p::next) { Icon(Md.SkipNext, "Siguiente", tint = PlayerInk, modifier = Modifier.size(30.dp)) }
    }
    }
}
