package com.musicdelux.player.ui.home

import com.musicdelux.player.ui.theme.Md
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicdelux.player.data.Mix
import com.musicdelux.player.data.SmartList
import com.musicdelux.player.data.Song
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.Routes
import com.musicdelux.player.ui.components.ArtworkImage
import com.musicdelux.player.ui.components.LocalActions
import com.musicdelux.player.ui.components.SectionTitle
import com.musicdelux.player.ui.components.SongRow
import com.musicdelux.player.ui.theme.Palette
import java.util.Calendar

private val MixColors = listOf(
    Color(0xFFE8543C), Color(0xFF2FA37A), Color(0xFF6A5AE0), Color(0xFFD9417F),
    Color(0xFF2B8FD6), Color(0xFFE0A030), Color(0xFF8E44AD), Color(0xFF16A085), Color(0xFFC0392B),
)

private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Buenos días"
    in 12..18 -> "Buenas tardes"
    else -> "Buenas noches"
}

@Composable
fun ForYouPage() {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val repo = c.repository
    val songs by repo.songs.collectAsStateWithLifecycle()
    val recent by repo.recentlyPlayed.collectAsStateWithLifecycle()
    val added by repo.recentlyAdded.collectAsStateWithLifecycle()
    val most by repo.mostPlayed.collectAsStateWithLifecycle()
    val favorites by repo.favorites.collectAsStateWithLifecycle()
    val month by repo.topThisMonth.collectAsStateWithLifecycle()
    val monthStats by repo.monthStats.collectAsStateWithLifecycle()
    val topArtists by repo.topArtists.collectAsStateWithLifecycle()
    val feed by repo.homeFeed.collectAsStateWithLifecycle()
    val featured = remember(songs.size) { songs.shuffled().take(10) }

    if (songs.isEmpty()) { NoMusic(); return }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        // Saludo + accesos rápidos
        item {
            Text(greeting(), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 10.dp))
        }
        item {
            val quick = buildList<Triple<String, List<Song>, () -> Unit>> {
                add(Triple("Mis favoritos", favorites) { actions.navigate(Routes.smart(SmartList.FAVORITES.key)) })
                add(Triple("Recientes", recent) { actions.navigate(Routes.smart(SmartList.RECENTLY_PLAYED.key)) })
                add(Triple("Más reproducidos", most) { actions.navigate(Routes.smart(SmartList.MOST_PLAYED.key)) })
                add(Triple("Recién agregadas", added) { actions.navigate(Routes.smart(SmartList.RECENTLY_ADDED.key)) })
                feed.mixes.take(2).forEachIndexed { i, m -> add(Triple(m.title, m.songs) { actions.navigate(Routes.mix(i)) }) }
            }
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                quick.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (title, list, onClick) -> QuickTile(title, list.firstOrNull(), Modifier.weight(1f), onClick) }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        if (monthStats.plays > 0) item { MonthCard(monthStats.plays, monthStats.minutes) }
        if (monthStats.plays > 0 || most.isNotEmpty()) item {
            Row(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF6A3DE8), Color(0xFF13A89E))))
                    .clickable { actions.navigate(Routes.WRAPPED) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Md.TrendingUp, null, tint = Color.White, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Tu ${Calendar.getInstance().get(Calendar.YEAR)} en música", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Text("Tus canciones, artistas y hábitos del año", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
                }
                Icon(Md.Forward, null, tint = Color.White)
            }
        }

        if (feed.mixes.isNotEmpty()) {
            item { SectionTitle("Tus mixes") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    itemsIndexed(feed.mixes) { i, m -> MixCard(m, MixColors[i % MixColors.size]) { actions.navigate(Routes.mix(i)) } }
                }
            }
        }
        if (feed.recommended.isNotEmpty()) {
            item { SectionTitle("Recomendados para ti") }
            item { SongCarousel(feed.recommended) { i -> c.player.playSongs(feed.recommended, i) } }
        }
        if (recent.isNotEmpty()) {
            item { SectionTitle("Escuchado recientemente", action = { MoreButton { actions.navigate(Routes.smart(SmartList.RECENTLY_PLAYED.key)) } }) }
            item { SongCarousel(recent.take(20)) { i -> c.player.playSongs(recent, i) } }
        }
        item { SectionTitle("Recién agregadas", action = { MoreButton { actions.navigate(Routes.smart(SmartList.RECENTLY_ADDED.key)) } }) }
        item { SongCarousel(added.take(20)) { i -> c.player.playSongs(added, i) } }

        if (month.isNotEmpty()) {
            item { SectionTitle("Lo más escuchado este mes") }
            item { SongCarousel(month.take(20), ranked = true) { i -> c.player.playSongs(month, i) } }
        }
        if (topArtists.isNotEmpty()) {
            item { SectionTitle("Tus artistas más escuchados") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(topArtists, key = { it.first.name }) { (artist, plays) ->
                        Column(
                            Modifier.width(112.dp).clickable { actions.navigate(Routes.artist(artist.name)) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            com.musicdelux.player.ui.components.ArtistImage(artist.name, artist.cover, Modifier.size(112.dp))
                            Spacer(Modifier.height(8.dp))
                            Text(artist.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("$plays reproducciones", style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary)
                        }
                    }
                }
            }
        }
        if (most.isNotEmpty()) {
            item { SectionTitle("Más escuchadas de todos los tiempos", action = { MoreButton { actions.navigate(Routes.smart(SmartList.MOST_PLAYED.key)) } }) }
            item { SongCarousel(most.take(20), ranked = true) { i -> c.player.playSongs(most, i) } }
        }
        if (feed.rediscover.isNotEmpty()) {
            item { SectionTitle("Para volver a escuchar") }
            item { SongCarousel(feed.rediscover) { i -> c.player.playSongs(feed.rediscover, i) } }
        }
        if (feed.unplayed.isNotEmpty()) {
            item { SectionTitle("Aún sin escuchar") }
            item { SongCarousel(feed.unplayed) { i -> c.player.playSongs(feed.unplayed, i) } }
        }
        item {
            SectionTitle("Destacado", action = {
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(Palette.SurfaceHigh)
                        .clickable { c.player.shuffleAll(songs) }.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Md.Shuffle, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Aleatorio", style = MaterialTheme.typography.labelLarge)
                }
            })
        }
        itemsIndexed(featured, key = { _, s -> "f${s.id}" }) { i, s -> SongRow(s, onClick = { c.player.playSongs(featured, i) }) }
    }
}

@Composable
private fun QuickTile(title: String, cover: Song?, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(56.dp).clip(RoundedCornerShape(8.dp)).background(Palette.SurfaceHigh).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkImage(cover, Modifier.size(56.dp), RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp), Md.QueueMusic)
        Text(
            title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
    }
}

@Composable
private fun MonthCard(plays: Int, minutes: Long) {
    Row(
        Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(Palette.Accent.copy(alpha = 0.85f), Palette.AccentDeep.copy(alpha = 0.75f))))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Md.Headphones, null, tint = Color.White, modifier = Modifier.size(36.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Tu mes en música", color = Color.White, style = MaterialTheme.typography.titleMedium)
            Text(
                "$plays reproducciones · " + if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min",
                color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyMedium,
            )
        }
        Icon(Md.TrendingUp, null, tint = Color.White)
    }
}

@Composable
private fun MixCard(mix: Mix, color: Color, onClick: () -> Unit) {
    Column(Modifier.width(156.dp).clickable(onClick = onClick)) {
        Box(Modifier.size(156.dp).clip(RoundedCornerShape(14.dp))) {
            ArtworkImage(mix.cover, Modifier.fillMaxSize(), RoundedCornerShape(0.dp))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, color.copy(alpha = 0.95f)))))
            Box(Modifier.fillMaxWidth().height(6.dp).background(color))
            Text(
                mix.title.removePrefix("Mix de ").removePrefix("Mix "), color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
            )
            Text("MIX", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 2.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(mix.subtitle, style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun MoreButton(onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(Palette.SurfaceHigh).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) { Text("Más", style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun SongCarousel(songs: List<Song>, ranked: Boolean = false, onPlay: (Int) -> Unit) {
    val actions = LocalActions.current
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        itemsIndexed(songs, key = { _, s -> s.id }) { i, s ->
            Column(Modifier.width(140.dp).clickable { onPlay(i) }) {
                Box {
                    ArtworkImage(s, Modifier.size(140.dp), RoundedCornerShape(14.dp))
                    if (ranked) {
                        Text(
                            "${i + 1}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 30.sp,
                            modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 2.dp),
                        )
                    }
                    Box(
                        Modifier.align(Alignment.BottomEnd).padding(8.dp).size(32.dp).clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Md.PlayArrow, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
                }
                Spacer(Modifier.height(8.dp))
                Text(s.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    s.displayArtist, style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { actions.navigate(Routes.artist(s.displayArtist)) },
                )
            }
        }
    }
}

