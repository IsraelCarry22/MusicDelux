package com.musicdelux.player.ui.player

import com.musicdelux.player.ui.theme.Md
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.musicdelux.player.data.Song
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.Routes
import com.musicdelux.player.ui.components.AnimatedHeart
import com.musicdelux.player.ui.components.ArtworkImage
import com.musicdelux.player.ui.components.LocalActions
import com.musicdelux.player.ui.components.marquee
import com.musicdelux.player.ui.formatTime
import com.musicdelux.player.ui.theme.Palette
import kotlin.math.roundToInt

private enum class PlayerSheet { NONE, QUEUE, TIMER, SPEED, MORE }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NowPlayingScreen(onClose: () -> Unit) {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val p = c.player
    val song by p.currentSong.collectAsStateWithLifecycle()
    val playing by p.isPlaying.collectAsStateWithLifecycle()
    val duration by p.duration.collectAsStateWithLifecycle()
    val shuffle by p.shuffle.collectAsStateWithLifecycle()
    val repeat by p.repeatMode.collectAsStateWithLifecycle()
    val position by p.position.collectAsStateWithLifecycle(0L)
    val favs by c.repository.favoriteIds.collectAsStateWithLifecycle()
    val vinyl by c.prefs.vinylMode.collectAsStateWithLifecycle()
    val eqOn by c.effects.enabled.collectAsStateWithLifecycle()
    val timerEnd by c.sleepTimer.endsAt.collectAsStateWithLifecycle()
    val params by p.playbackParameters.collectAsStateWithLifecycle()
    val solid by c.prefs.solidPlayer.collectAsStateWithLifecycle()
    val color by rememberArtworkColor(if (solid) null else song)
    val ink = if (solid) Palette.TextPrimary else Color.White
    val abA by p.abA.collectAsStateWithLifecycle()
    val abB by p.abB.collectAsStateWithLifecycle()

    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var sheet by remember { mutableStateOf(PlayerSheet.NONE) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val offsetY by animateFloatAsState(dragY, label = "drag")

    val s = song ?: return

    androidx.compose.runtime.CompositionLocalProvider(LocalPlayerInk provides ink) {
    Box(
        Modifier
            .fillMaxSize()
            .offset { IntOffset(0, offsetY.roundToInt()) }
            .background(
                // Color fijo: el fondo del tema, sin degradado de la portada.
                if (solid) Brush.verticalGradient(listOf(Palette.Background, Palette.Background))
                else Brush.verticalGradient(listOf(color, color.darken(0.55f), Color(0xFF0B0B0C)))
            )
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = { if (dragY > 280f) onClose(); dragY = 0f },
                    onDragCancel = { dragY = 0f },
                    onVerticalDrag = { _, d -> dragY = (dragY + d).coerceAtLeast(0f) },
                )
            }
    ) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp)) {
            // Barra superior
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Md.KeyboardArrowDown, "Cerrar", tint = PlayerInk, modifier = Modifier.size(32.dp)) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("REPRODUCIENDO DESDE", fontSize = 10.sp, letterSpacing = 1.5.sp, color = PlayerInk.copy(alpha = 0.6f))
                    Text(s.displayAlbum, fontSize = 13.sp, color = PlayerInk, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                // Repetir tramo A‑B
                val abLabel = when { abA == null -> "A‑B"; abB == null -> "A‑…"; else -> "A‑B ✕" }
                Text(
                    abLabel,
                    Modifier.clip(RoundedCornerShape(50))
                        .background(if (abA != null) Palette.Accent else PlayerInk.copy(alpha = 0.12f))
                        .clickable {
                            p.abCycle()
                            actions.feedback(
                                when { abA == null -> "Punto A marcado: toca otra vez para el punto B"; abB == null -> "Repitiendo el tramo A‑B"; else -> "Repetición A‑B desactivada" },
                                Md.Repeat,
                            )
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    color = PlayerInk, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                )
            }

            // Portada / vinilo / letras
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                AnimatedContent(showLyrics, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "art") { lyricsMode ->
                    if (lyricsMode) {
                        LyricsView(s, position, Modifier.fillMaxSize())
                    } else {
                        // Toque: letras · mantener pulsado: cambiar la portada de esta canción.
                        Box(
                            Modifier.fillMaxSize().combinedClickable(
                                interactionSource = null, indication = null,
                                onLongClick = { actions.pickCover(s) },
                                onClick = { showLyrics = true },
                            ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (vinyl) VinylArt(s, playing) else CoverArt(s, playing)
                        }
                    }
                }
            }

            // Título + acciones
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.title, color = PlayerInk, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.marquee())
                    Text(
                        s.displayArtist, color = PlayerInk.copy(alpha = 0.7f), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { actions.navigate(Routes.artist(s.displayArtist)) },
                    )
                }
                val fav = s.id in favs
                AnimatedHeart(fav, onToggle = {
                    c.repository.toggleFavorite(s.id)
                    actions.feedback(if (fav) "Quitada de favoritos" else "Añadida a favoritos", if (fav) Md.FavoriteBorder else Md.Favorite)
                })
                IconButton(onClick = { c.prefs.setVinyl(!vinyl) }) {
                    Icon(if (vinyl) Md.Image else Md.Album, "Cambiar estilo", tint = PlayerInk)
                }
                IconButton(onClick = { actions.showSongMenu(s, null) }) {
                    Icon(Md.MoreHoriz, "Más opciones", tint = PlayerInk)
                }
            }

            Spacer(Modifier.height(12.dp))
            SeekBar(position, duration, abA, abB, onSeek = p::seekTo, onBack = { p.seekBy(-10_000) }, onForward = { p.seekBy(10_000) })
            Spacer(Modifier.height(8.dp))

            // Controles principales
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = p::toggleShuffle) {
                    Icon(Md.Shuffle, "Aleatorio", tint = if (shuffle) Palette.Accent else PlayerInk)
                }
                IconButton(onClick = p::previous, modifier = Modifier.size(56.dp)) {
                    Icon(Md.SkipPrevious, "Anterior", tint = PlayerInk, modifier = Modifier.size(40.dp))
                }
                Box(
                    Modifier.size(76.dp).clip(CircleShape).background(PlayerInk).clickable(onClick = p::togglePlay),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (playing) Md.Pause else Md.PlayArrow, "Reproducir", tint = if (solid) Palette.Background else Color.Black, modifier = Modifier.size(40.dp))
                }
                IconButton(onClick = p::next, modifier = Modifier.size(56.dp)) {
                    Icon(Md.SkipNext, "Siguiente", tint = PlayerInk, modifier = Modifier.size(40.dp))
                }
                IconButton(onClick = p::cycleRepeat) {
                    Icon(
                        if (repeat == Player.REPEAT_MODE_ONE) Md.RepeatOne else Md.Repeat, "Repetir",
                        tint = if (repeat == Player.REPEAT_MODE_OFF) PlayerInk else Palette.Accent,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            // Herramientas
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceAround) {
                ToolButton(Md.Tune, if (eqOn) "Ecualizador (activo)" else "Ecualizador", eqOn) { onClose(); actions.navigate(Routes.EQUALIZER) }
                ToolButton(Md.Lyrics, "Letras", showLyrics) { showLyrics = !showLyrics }
                ToolButton(Md.QueueMusic, "Cola", false) { sheet = PlayerSheet.QUEUE }
            }
        }
    }
    }

    when (sheet) {
        PlayerSheet.QUEUE -> QueueSheet { sheet = PlayerSheet.NONE }
        PlayerSheet.TIMER -> SleepTimerSheet { sheet = PlayerSheet.NONE }
        PlayerSheet.SPEED -> SpeedSheet { sheet = PlayerSheet.NONE }
        PlayerSheet.MORE -> Unit
        PlayerSheet.NONE -> Unit
    }
}

fun speedLabel(speed: Float): String =
    "%.2f".format(speed).trimEnd('0').trimEnd('.', ',') + "x"

@Composable
private fun ToolButton(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    // Solo el icono (la etiqueta queda para lectores de pantalla).
    IconButton(onClick = onClick, modifier = Modifier.size(52.dp)) {
        Icon(icon, label, tint = if (active) Palette.Accent else PlayerInk.copy(alpha = 0.85f), modifier = Modifier.size(26.dp))
    }
}

@Composable
private fun CoverArt(song: Song, playing: Boolean) {
    val scale by animateFloatAsState(if (playing) 1f else 0.88f, tween(400), label = "scale")
    ArtworkImage(
        song,
        Modifier
            .fillMaxWidth(scale)
            .aspectRatio(1f)
            .shadow(24.dp, RoundedCornerShape(16.dp)),
        RoundedCornerShape(16.dp),
    )
}

@Composable
private fun VinylArt(song: Song, playing: Boolean) {
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(playing) {
        while (playing) {
            rotation.animateTo(rotation.value + 360f, tween(14_000, easing = LinearEasing))
        }
    }
    Box(Modifier.fillMaxWidth(0.92f).aspectRatio(1f), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().rotate(rotation.value).shadow(20.dp, CircleShape).clip(CircleShape).background(Color(0xFF101012)), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                for (i in 0 until 18) {
                    drawCircle(Color.White.copy(alpha = 0.04f + (i % 3) * 0.015f), radius = r * (0.62f + i * 0.02f), style = Stroke(1.2f))
                }
                drawCircle(
                    Brush.linearGradient(listOf(Color.White.copy(alpha = 0.10f), Color.Transparent, Color.White.copy(alpha = 0.06f))),
                    radius = r,
                )
            }
            ArtworkImage(song, Modifier.fillMaxSize(0.58f), CircleShape)
            Box(Modifier.size(14.dp).clip(CircleShape).background(Color(0xFF0B0B0C)))
        }
    }
}

@Composable
private fun SeekBar(position: Long, duration: Long, abA: Long?, abB: Long?, onSeek: (Long) -> Unit, onBack: () -> Unit, onForward: () -> Unit) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val fraction = dragging ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    Column {
        if (abA != null && duration > 0) {
            // Marcas del tramo A‑B sobre la barra
            Canvas(Modifier.fillMaxWidth().height(6.dp).padding(horizontal = 10.dp)) {
                val a = abA.toFloat() / duration * size.width
                val b = (abB ?: abA).toFloat() / duration * size.width
                drawRect(Palette.Accent.copy(alpha = 0.6f), topLeft = androidx.compose.ui.geometry.Offset(a, 0f),
                    size = androidx.compose.ui.geometry.Size((b - a).coerceAtLeast(4f), size.height))
            }
        }
        Slider(
            value = fraction,
            onValueChange = { dragging = it },
            onValueChangeFinished = { dragging?.let { onSeek((it * duration).toLong()) }; dragging = null },
            colors = SliderDefaults.colors(
                thumbColor = PlayerInk, activeTrackColor = PlayerInk, inactiveTrackColor = PlayerInk.copy(alpha = 0.25f),
            ),
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Md.Replay10, "-10 s", tint = PlayerInk.copy(alpha = 0.85f)) }
            Text(formatTime((fraction * duration).toLong()), color = PlayerInk.copy(alpha = 0.8f), fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            Text(formatTime(duration), color = PlayerInk.copy(alpha = 0.8f), fontSize = 13.sp)
            IconButton(onClick = onForward) { Icon(Md.Forward10, "+10 s", tint = PlayerInk.copy(alpha = 0.85f)) }
        }
    }
}

