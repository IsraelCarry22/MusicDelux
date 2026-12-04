package com.musicdelux.player.ui.components

import com.musicdelux.player.ui.theme.Md
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.musicdelux.player.data.Song
import com.musicdelux.player.ui.normalized
import com.musicdelux.player.ui.songsLabel
import com.musicdelux.player.ui.theme.Palette

enum class FilterDim(val label: String, val icon: ImageVector) {
    GENRE("Género", Md.Category),
    ARTIST("Artista", Md.Person),
    ALBUM("Álbum", Md.Album),
}

@Immutable
data class SongFilter(
    val genre: String? = null,
    val artist: String? = null,
    val albumId: Long? = null,
    val albumTitle: String? = null,
) {
    val isActive get() = genre != null || artist != null || albumId != null

    fun matches(s: Song, skip: FilterDim? = null): Boolean =
        (skip == FilterDim.GENRE || genre == null || s.genreLabel == genre) &&
            (skip == FilterDim.ARTIST || artist == null || s.displayArtist == artist) &&
            (skip == FilterDim.ALBUM || albumId == null || s.albumId == albumId)

    fun apply(songs: List<Song>): List<Song> = if (!isActive) songs else songs.filter { matches(it) }

    fun valueOf(dim: FilterDim): String? = when (dim) {
        FilterDim.GENRE -> genre
        FilterDim.ARTIST -> artist
        FilterDim.ALBUM -> albumTitle
    }

    fun cleared(dim: FilterDim) = when (dim) {
        FilterDim.GENRE -> copy(genre = null)
        FilterDim.ARTIST -> copy(artist = null)
        FilterDim.ALBUM -> copy(albumId = null, albumTitle = null)
    }
}

val Song.genreLabel: String get() = genre ?: "Sin género"

private data class FilterOption(val key: String, val label: String, val count: Int, val cover: Song, val albumId: Long? = null)

/** Fila de chips para filtrar por género, artista y álbum. Las opciones se adaptan a los demás filtros activos. */
@Composable
fun FilterBar(
    source: List<Song>,
    filter: SongFilter,
    onChange: (SongFilter) -> Unit,
    dims: List<FilterDim> = FilterDim.entries,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
) {
    var picking by remember { mutableStateOf<FilterDim?>(null) }
    LazyRow(
        modifier.fillMaxWidth().padding(vertical = 6.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) item { leading() }
        item {
            Icon(Md.FilterList, null, tint = if (filter.isActive) Palette.Accent else Palette.TextSecondary, modifier = Modifier.size(20.dp))
        }
        items(dims) { dim ->
            val value = filter.valueOf(dim)
            val bg by animateColorAsState(if (value != null) Palette.Accent else Palette.SurfaceHigh, label = "chip")
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(bg).clickable { picking = dim }
                    .padding(start = 12.dp, end = if (value != null) 6.dp else 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    value ?: dim.label, style = MaterialTheme.typography.labelLarge, color = if (value != null) Color.White else Palette.TextPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp),
                )
                if (value != null) {
                    Icon(Md.Close, "Quitar filtro", tint = Color.White,
                        modifier = Modifier.padding(start = 4.dp).size(18.dp).clip(RoundedCornerShape(50)).clickable { onChange(filter.cleared(dim)) })
                } else Icon(Md.ArrowDropDown, null, tint = Palette.TextPrimary, modifier = Modifier.size(20.dp))
            }
        }
        if (filter.isActive) item {
            Text("Limpiar", color = Palette.Accent, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onChange(SongFilter()) }.padding(8.dp))
        }
    }
    picking?.let { dim ->
        FilterPicker(dim, source.filter { filter.matches(it, skip = dim) }, onDismiss = { picking = null }) { opt ->
            onChange(
                when (dim) {
                    FilterDim.GENRE -> filter.copy(genre = opt.key)
                    FilterDim.ARTIST -> filter.copy(artist = opt.key)
                    FilterDim.ALBUM -> filter.copy(albumId = opt.albumId, albumTitle = opt.label)
                }
            )
            picking = null
        }
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterPicker(dim: FilterDim, songs: List<Song>, onDismiss: () -> Unit, onPick: (FilterOption) -> Unit) {
    var query by remember { mutableStateOf("") }
    val options = remember(songs, dim) {
        when (dim) {
            FilterDim.GENRE -> songs.groupBy { it.genreLabel }.map { (k, v) -> FilterOption(k, k, v.size, v.first()) }
            FilterDim.ARTIST -> songs.groupBy { it.displayArtist }.map { (k, v) -> FilterOption(k, k, v.size, v.first()) }
            FilterDim.ALBUM -> songs.groupBy { it.albumId }.map { (k, v) -> FilterOption(k.toString(), v.first().displayAlbum, v.size, v.first(), k) }
        }.sortedBy { it.label.normalized() }
    }
    val q = query.trim().normalized()
    val shown = if (q.isEmpty()) options else options.filter { it.label.normalized().contains(q) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Palette.Surface) {
        Column(Modifier.fillMaxHeight(0.8f).navigationBarsPadding()) {
            Text("Filtrar por ${dim.label.lowercase()}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp))
            TextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("Buscar ${dim.label.lowercase()}…") },
                leadingIcon = { Icon(Md.Search, null) },
                shape = RoundedCornerShape(50),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Palette.SurfaceHigh, unfocusedContainerColor = Palette.SurfaceHigh,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, cursorColor = Palette.Accent,
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            )
            LazyColumn {
                items(shown, key = { it.key }) { o ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(o) }.padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (dim == FilterDim.GENRE) {
                            Column(Modifier.size(44.dp)) { IconTile(dim.icon, Palette.TextSecondary) }
                        } else {
                            ArtworkImage(o.cover, Modifier.size(44.dp),
                                if (dim == FilterDim.ARTIST) RoundedCornerShape(50) else RoundedCornerShape(8.dp), dim.icon)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(o.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(songsLabel(o.count), style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary)
                        }
                    }
                }
            }
        }
    }
}
