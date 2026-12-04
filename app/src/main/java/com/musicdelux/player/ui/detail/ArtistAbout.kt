package com.musicdelux.player.ui.detail

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.musicdelux.player.data.ArtistInfo
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.Routes
import com.musicdelux.player.ui.components.LocalActions
import com.musicdelux.player.ui.theme.Md
import com.musicdelux.player.ui.theme.Palette

/**
 * Carga la información del artista: primero la guardada (sin red); si no hay o tiene más de
 * 30 días, se descarga en segundo plano solo con conexión y con "Portadas en línea" activado.
 */
@Composable
fun rememberArtistInfo(name: String): ArtistInfo? {
    val c = LocalContainer.current
    val online by c.network.online.collectAsStateWithLifecycle()
    val enabled by c.prefs.onlineCovers.collectAsStateWithLifecycle()
    var info by remember(name) { mutableStateOf<ArtistInfo?>(null) }
    LaunchedEffect(name, online, enabled) {
        if (info == null) info = c.artistInfo.cached(name)
        val stale = info == null || System.currentTimeMillis() - info!!.fetchedAt > 30L * 86_400_000L
        if (stale && online && enabled) c.artistInfo.fetch(name)?.let { info = it }
    }
    return info
}

/** Biografía corta; al tocarla se despliega completa. */
@Composable
fun ArtistBio(info: ArtistInfo) {
    val bio = info.bio ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp)).background(Palette.TextPrimary.copy(alpha = 0.05f))
            .clickable { expanded = !expanded }.padding(14.dp).animateContentSize(),
    ) {
        Text("Biografía", style = MaterialTheme.typography.titleSmall)
        Text(
            bio, Modifier.padding(top = 6.dp), fontSize = 13.sp, lineHeight = 19.sp, color = Palette.TextSecondary,
            maxLines = if (expanded) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
        )
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (expanded) "Ver menos" else "Leer más", fontSize = 12.sp, color = Palette.Accent, modifier = Modifier.weight(1f))
            if (expanded && info.bioUrl != null) Text(
                "Fuente: ${info.bioSource ?: "Wikipedia"}", fontSize = 11.sp, color = Palette.TextSecondary,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable {
                    runCatching {
                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(info.bioUrl)))
                    }
                }.padding(4.dp),
            )
        }
    }
}

/** Fila de artistas parecidos; los que tienes en tu biblioteca se pueden abrir. */
@Composable
fun SimilarArtists(info: ArtistInfo) {
    if (info.similar.isEmpty()) return
    val c = LocalContainer.current
    val actions = LocalActions.current
    val songs by c.repository.songs.collectAsStateWithLifecycle()
    val mine = remember(songs) {
        songs.flatMap { it.displayArtist.split(Regex("""\s*(,|;|&| feat\.? | ft\.? )\s*""", RegexOption.IGNORE_CASE)) }
            .associateBy { it.trim().lowercase() }
    }
    val sorted = remember(info, mine) { info.similar.sortedByDescending { mine.containsKey(it.name.lowercase()) } }
    Column(Modifier.padding(top = 18.dp)) {
        Text("Artistas similares", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
        Text(
            "Los marcados están en tu biblioteca", fontSize = 12.sp, color = Palette.TextSecondary,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(sorted, key = { it.name }) { a ->
                val local = mine[a.name.lowercase()]
                Column(
                    Modifier.width(92.dp).clip(RoundedCornerShape(12.dp)).clickable {
                        if (local != null) actions.navigate(Routes.artist(local.trim()))
                        else actions.feedback("${a.name} no está en tu biblioteca", Md.Person)
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box {
                        if (local != null) com.musicdelux.player.ui.components.ArtistImage(local.trim(), null, Modifier.size(84.dp))
                        else AsyncImage(
                            a.imageUrl.ifBlank { null }, a.name,
                            Modifier.size(84.dp).clip(CircleShape).background(Palette.SurfaceHigh), contentScale = ContentScale.Crop,
                        )
                        if (local != null) Box(
                            Modifier.align(Alignment.BottomEnd).size(24.dp).clip(CircleShape).background(Palette.Accent),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Md.Check, null, Modifier.size(16.dp), tint = androidx.compose.ui.graphics.Color.White) }
                    }
                    Text(
                        a.name, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        color = if (local != null) Palette.TextPrimary else Palette.TextSecondary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}
