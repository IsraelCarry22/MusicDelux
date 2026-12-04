package com.musicdelux.player.ui.components

import com.musicdelux.player.ui.theme.Md
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.musicdelux.player.data.Song
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.formatTime
import com.musicdelux.player.ui.theme.Palette

/** Foto del artista elegida por el usuario o, si no hay, la portada de una de sus canciones. */
@Composable
fun ArtistImage(
    name: String,
    fallback: Song?,
    modifier: Modifier = Modifier,
    shape: Shape = androidx.compose.foundation.shape.CircleShape,
) {
    val images by com.musicdelux.player.ui.LocalContainer.current.artistImages.paths
        .collectAsStateWithLifecycle()
    val path = images[name.trim().lowercase()]
    if (path == null) {
        ArtworkImage(fallback, modifier, shape, Md.Person)
    } else {
        Box(modifier.clip(shape).background(Palette.SurfaceHigh), contentAlignment = Alignment.Center) {
            SubcomposeAsyncImage(
                model = java.io.File(path),
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                error = { PlaceholderIcon(Md.Person) },
            )
        }
    }
}

@Composable
fun ArtworkImage(
    song: Song?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp),
    placeholderIcon: ImageVector = Md.MusicNote,
) {
    Box(modifier.clip(shape).background(Palette.SurfaceHigh), contentAlignment = Alignment.Center) {
        if (song == null) {
            PlaceholderIcon(placeholderIcon)
        } else {
            SubcomposeAsyncImage(
                model = song.artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = { PlaceholderIcon(placeholderIcon) },
                error = { PlaceholderIcon(placeholderIcon) },
            )
        }
    }
}

@Composable
private fun PlaceholderIcon(icon: ImageVector) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Palette.TextSecondary.copy(alpha = 0.6f), modifier = Modifier.fillMaxSize(0.45f))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val container = LocalContainer.current
    val current by container.player.currentSong.collectAsStateWithLifecycle()
    val isCurrent = current?.id == song.id
    val actions = LocalActions.current
    Row(
        modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick ?: { actions.showSongMenu(song, null) })
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp)) {
            ArtworkImage(song, Modifier.fillMaxSize())
            if (isCurrent) {
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) { Icon(Md.GraphicEq, null, tint = Palette.Accent) }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrent) Palette.Accent else Palette.TextPrimary,
            )
            Text(
                "${song.displayArtist} · ${formatTime(song.duration)}", maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (trailing != null) trailing() else {
            IconButton(onClick = { actions.showSongMenu(song, null) }) {
                Icon(Md.MoreHoriz, "Opciones", tint = Palette.TextSecondary)
            }
        }
    }
}

/** Fila genérica (álbum, artista, carpeta, género, lista). */
@Composable
fun CollectionRow(
    title: String,
    subtitle: String,
    leading: @Composable () -> Unit,
    onClick: () -> Unit,
    onMore: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp)) { leading() }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        }
        if (onMore != null) IconButton(onClick = onMore) {
            Icon(Md.MoreHoriz, "Opciones", tint = Palette.TextSecondary)
        }
    }
}

@Composable
fun IconTile(icon: ImageVector, tint: Color, background: Color = Palette.SurfaceHigh, shape: Shape = RoundedCornerShape(10.dp)) {
    Box(Modifier.fillMaxSize().clip(shape).background(background), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(28.dp))
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 20.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
fun CountHeader(text: String, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = Palette.TextSecondary, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
fun SimpleTopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(Md.ArrowBack, "Atrás") }
        Text(
            title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 4.dp)
        )
        actions()
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, message: String, action: Pair<String, () -> Unit>? = null) {
    Column(
        Modifier.fillMaxWidth().padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = Palette.TextSecondary, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            AccentButton(action.first, onClick = action.second)
        }
    }
}

@Composable
fun AccentButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    Button(
        onClick = onClick, modifier = modifier, shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = Palette.Accent, contentColor = Color.White),
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp))
        }
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SoftButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    Button(
        onClick = onClick, modifier = modifier, shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = Palette.SurfaceHigh, contentColor = Palette.TextPrimary),
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp)); Spacer(Modifier.width(6.dp))
        }
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.marquee(): Modifier = this.basicMarquee(iterations = Int.MAX_VALUE)

@Composable
fun RoundArt(song: Song?, size: Dp) = ArtworkImage(song, Modifier.size(size), CircleShape)
