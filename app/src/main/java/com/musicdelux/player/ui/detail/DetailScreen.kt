package com.musicdelux.player.ui.detail

import com.musicdelux.player.ui.theme.Md
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicdelux.player.data.SmartList
import com.musicdelux.player.data.Song
import com.musicdelux.player.data.extractArtworkColor
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.components.AccentButton
import com.musicdelux.player.ui.components.AlphabetScroller
import com.musicdelux.player.ui.components.FilterBar
import com.musicdelux.player.ui.components.FilterDim
import com.musicdelux.player.ui.components.SongFilter
import com.musicdelux.player.ui.components.letterIndex
import com.musicdelux.player.ui.components.ArtworkImage
import com.musicdelux.player.ui.components.ConfirmDialog
import com.musicdelux.player.ui.components.EmptyState
import com.musicdelux.player.ui.components.LocalActions
import com.musicdelux.player.ui.components.MenuAction
import com.musicdelux.player.ui.components.SoftButton
import com.musicdelux.player.ui.components.SongRow
import com.musicdelux.player.ui.components.TextInputDialog
import com.musicdelux.player.ui.formatTotal
import com.musicdelux.player.ui.songsLabel
import com.musicdelux.player.ui.theme.Palette

private enum class DetailSort(val label: String) {
    ORIGINAL("Orden"), TITLE("A–Z"), ARTIST("Artista"), ALBUM("Álbum"), ADDED("Recientes");

    fun menuLabel(type: String) = when (this) {
        ORIGINAL -> when (type) { "album" -> "Orden del álbum"; "playlist" -> "Orden de la lista"; "smart" -> "Orden predeterminado"; else -> "Orden original" }
        TITLE -> "Título (A–Z)"
        ARTIST -> "Artista (A–Z)"
        ALBUM -> "Álbum (A–Z)"
        ADDED -> "Recién añadidas"
    }
}

private data class DetailData(
    val title: String,
    val subtitle: String,
    val songs: List<Song>,
    val icon: ImageVector,
    val round: Boolean = false,
)

@Composable
fun DetailScreen(type: String, key: String) {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val repo = c.repository

    val albums by repo.albums.collectAsStateWithLifecycle()
    val artists by repo.artists.collectAsStateWithLifecycle()
    val genres by repo.genres.collectAsStateWithLifecycle()
    val folders by repo.folders.collectAsStateWithLifecycle()
    val playlists by repo.playlists.collectAsStateWithLifecycle()
    val feed by repo.homeFeed.collectAsStateWithLifecycle()
    val rulePlaylists by repo.rulePlaylists.collectAsStateWithLifecycle()
    val ruleId = if (type == "rules") key.toLongOrNull() else null
    val smart = SmartList.of(key)
    val smartSongs by (smart?.let { repo.smartList(it) } ?: repo.favorites).collectAsStateWithLifecycle()

    val playlistId = if (type == "playlist") key.toLongOrNull() else null
    val data: DetailData? = when (type) {
        "album" -> albums.firstOrNull { it.id == key.toLongOrNull() }?.let {
            DetailData(it.title, it.artist + if (it.year > 0) " · ${it.year}" else "", it.songs, Md.Album)
        }
        "artist" -> artists.firstOrNull { it.name == key }?.let {
            DetailData(it.name, "${it.albumCount} ${if (it.albumCount == 1) "álbum" else "álbumes"}", it.songs, Md.Person, round = true)
        }
        "genre" -> genres.firstOrNull { it.name == key }?.let { DetailData(it.name, "Género", it.songs, Md.QueueMusic) }
        "folder" -> folders.firstOrNull { it.path == key }?.let { DetailData(it.name, it.path, it.songs, Md.Folder) }
        "playlist" -> playlists.firstOrNull { it.id == playlistId }?.let { DetailData(it.name, "Lista de reproducción", it.songs, Md.QueueMusic) }
        "mix" -> feed.mixes.getOrNull(key.toIntOrNull() ?: -1)?.let { DetailData(it.title, it.subtitle, it.songs, Md.QueueMusic) }
        "smart" -> smart?.let { DetailData(it.title, "Lista automática", smartSongs, Md.QueueMusic) }
        "rules" -> rulePlaylists.firstOrNull { it.id == ruleId }?.let {
            DetailData(it.name, "Lista inteligente · ${it.rules.size} ${if (it.rules.size == 1) "regla" else "reglas"} · se actualiza sola", it.songs, Md.Tune)
        }
        else -> null
    }

    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var reorder by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(SongFilter()) }
    val dims = when (type) {
        "album" -> listOf(FilterDim.GENRE, FilterDim.ARTIST)
        "artist" -> listOf(FilterDim.GENRE, FilterDim.ALBUM)
        "genre" -> listOf(FilterDim.ARTIST, FilterDim.ALBUM)
        else -> FilterDim.entries
    }
    val alphabeticByDefault = type in setOf("artist", "genre", "folder")
    var sort by remember { mutableStateOf(if (alphabeticByDefault) DetailSort.TITLE else DetailSort.ORIGINAL) }
    var sortMenu by remember { mutableStateOf(false) }
    val allSongs = data?.songs.orEmpty()
    val shown = remember(allSongs, filter, sort) {
        val list = filter.apply(allSongs)
        val byText = { f: (Song) -> String -> list.sortedWith(compareBy(java.text.Collator.getInstance(java.util.Locale("es")).apply { strength = java.text.Collator.PRIMARY }) { s: Song -> f(s) }) }
        when (sort) {
            DetailSort.ORIGINAL -> list
            DetailSort.TITLE -> byText { it.title }
            DetailSort.ARTIST -> byText { it.displayArtist }
            DetailSort.ALBUM -> byText { it.displayAlbum }
            DetailSort.ADDED -> list.sortedByDescending { it.dateAdded }
        }
    }
    val listState = rememberLazyListState()
    // Barra A-Z cuando la lista está en orden alfabético.
    val index = remember(shown, sort) {
        if (shown.size < 8) emptyMap() else when (sort) {
            DetailSort.TITLE -> letterIndex(shown, 3) { it.title }
            DetailSort.ARTIST -> letterIndex(shown, 3) { it.displayArtist }
            DetailSort.ALBUM -> letterIndex(shown, 3) { it.displayAlbum }
            else -> emptyMap()
        }
    }

    val context = LocalContext.current
    var tint by remember { mutableStateOf(Palette.SurfaceHigh) }
    val cover = data?.songs?.firstOrNull()
    LaunchedEffect(cover?.id) {
        tint = cover?.let { extractArtworkColor(context, it.artwork) }?.let { Color(it) } ?: Palette.SurfaceHigh
    }
    val animatedTint by animateColorAsState(tint, label = "tint")

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to animatedTint.copy(alpha = 0.85f), 0.45f to Palette.Background))) {
        val artistInfo = if (type == "artist") rememberArtistInfo(key) else null
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(end = if (index.isEmpty()) 0.dp else 22.dp)) {
            item {
                Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = actions.back) { Icon(Md.KeyboardArrowDown, "Atrás", Modifier.size(30.dp)) }
                    Spacer(Modifier.weight(1f))
                    if (data != null) IconButton(onClick = {
                        val extra = buildList {
                            if (playlistId != null) {
                                add(MenuAction("Cambiar nombre", Md.Edit) { renaming = true })
                                add(MenuAction(if (reorder) "Terminar de ordenar" else "Ordenar canciones", Md.KeyboardArrowUp) { reorder = !reorder })
                                add(MenuAction("Eliminar lista", Md.Delete) { deleting = true })
                            }
                            if (ruleId != null) {
                                add(MenuAction("Editar reglas", Md.Tune) { actions.editRules(ruleId) })
                                add(MenuAction("Eliminar lista inteligente", Md.Delete) { deleting = true })
                            }
                            if (type == "artist") add(MenuAction("Cambiar imagen del artista", Md.Person) {
                                actions.pickArtistImage(key, data.songs.firstOrNull())
                            })
                            if (type == "folder") add(MenuAction("Ocultar carpeta", Md.VisibilityOff) {
                                c.prefs.setFolderHidden(key, true); actions.back()
                            })
                        }
                        actions.showCollectionMenu(data.title, data.songs, extra)
                    }) { Icon(Md.MoreVert, "Opciones") }
                }
            }
            if (data == null) {
                item { EmptyState(Md.QueueMusic, "No encontrado", "Este elemento ya no existe.") }
                return@LazyColumn
            }
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (type == "artist") {
                        // Toca la foto para cambiarla (buscar en línea, galería o navegador).
                        com.musicdelux.player.ui.components.ArtistImage(
                            key, data.songs.firstOrNull(),
                            Modifier.size(200.dp).clip(CircleShape).clickable { actions.pickArtistImage(key, data.songs.firstOrNull()) },
                        )
                    } else ArtworkImage(
                        data.songs.firstOrNull(), Modifier.size(200.dp),
                        if (data.round) CircleShape else RoundedCornerShape(18.dp), data.icon,
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(data.title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(data.subtitle, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${songsLabel(data.songs.size)} · ${formatTotal(data.songs.sumOf { it.duration })}",
                        style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AccentButton("Reproducir", Modifier.weight(1f), Md.PlayArrow) { c.player.playSongs(shown) }
                        SoftButton("Aleatorio", Modifier.weight(1f), Md.Shuffle) { c.player.shuffleAll(shown) }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
            if (type == "artist" && artistInfo?.bio != null) item { ArtistBio(artistInfo) }
            item {
                if (data.songs.size > 1) FilterBar(data.songs, filter, { filter = it }, dims, leading = {
                    Box {
                        Row(
                            Modifier.clip(RoundedCornerShape(50))
                                .background(if (sort != DetailSort.ORIGINAL) Palette.TextPrimary else Palette.SurfaceHigh)
                                .clickable { sortMenu = true }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val on = sort != DetailSort.ORIGINAL
                            Icon(Md.Sort, null, tint = if (on) Palette.Background else Palette.TextPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(sort.label, style = MaterialTheme.typography.labelLarge, color = if (on) Palette.Background else Palette.TextPrimary)
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            DetailSort.entries.forEach { o ->
                                DropdownMenuItem(
                                    text = { Text(o.menuLabel(type), color = if (o == sort) Palette.Accent else Palette.TextPrimary) },
                                    onClick = { sort = o; sortMenu = false },
                                )
                            }
                        }
                    }
                })
            }
            if (data.songs.isEmpty()) {
                item { EmptyState(Md.QueueMusic, "Sin canciones", "Añade canciones desde el menú ⋯ de cualquier canción.") }
            }
            itemsIndexed(shown, key = { _, s -> s.id }) { i, s ->
                SongRow(
                    s, onClick = { c.player.playSongs(shown, i) },
                    onLongClick = { actions.showSongMenu(s, playlistId) },
                    trailing = if (reorder && playlistId != null && !filter.isActive && sort == DetailSort.ORIGINAL) {
                        {
                            Row {
                                IconButton(enabled = i > 0, onClick = { repo.movePlaylistSong(playlistId, i, i - 1) }) { Icon(Md.KeyboardArrowUp, "Subir") }
                                IconButton(enabled = i < data.songs.lastIndex, onClick = { repo.movePlaylistSong(playlistId, i, i + 1) }) { Icon(Md.KeyboardArrowDown, "Bajar") }
                            }
                        }
                    } else {
                        { IconButton(onClick = { actions.showSongMenu(s, playlistId) }) { Icon(Md.MoreVert, "Opciones", tint = Palette.TextSecondary) } }
                    },
                )
            }
            if (type == "artist" && artistInfo != null) item { SimilarArtists(artistInfo) }
            item { Spacer(Modifier.height(24.dp)) }
        }
        AlphabetScroller(listState, index)
    }

    if (renaming && playlistId != null) {
        TextInputDialog("Cambiar nombre", data?.title.orEmpty(), "Guardar", onDismiss = { renaming = false }) {
            repo.renamePlaylist(playlistId, it); renaming = false
        }
    }
    if (deleting && ruleId != null) {
        ConfirmDialog("Eliminar lista inteligente", "¿Eliminar \"${data?.title.orEmpty()}\"? Las canciones no se borran.", "Eliminar",
            onDismiss = { deleting = false }) { repo.deleteRulePlaylist(ruleId); actions.back() }
    }
    if (deleting && playlistId != null) {
        ConfirmDialog("Eliminar lista", "¿Eliminar \"${data?.title}\"? Las canciones no se borran del teléfono.", "Eliminar",
            onDismiss = { deleting = false }) { repo.deletePlaylist(playlistId); actions.back() }
    }
}
