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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicdelux.player.data.SmartList
import com.musicdelux.player.data.Folder
import com.musicdelux.player.data.Song
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.Routes
import com.musicdelux.player.ui.components.AlphabetScroller
import com.musicdelux.player.ui.components.ArtworkImage
import com.musicdelux.player.ui.components.CollectionRow
import com.musicdelux.player.ui.components.ConfirmDialog
import com.musicdelux.player.ui.components.CountHeader
import com.musicdelux.player.ui.components.EmptyState
import com.musicdelux.player.ui.components.FilterBar
import com.musicdelux.player.ui.components.FilterDim
import com.musicdelux.player.ui.components.IconTile
import com.musicdelux.player.ui.components.LocalActions
import com.musicdelux.player.ui.components.MenuAction
import com.musicdelux.player.ui.components.ArtistImage
import com.musicdelux.player.ui.components.SectionTitle
import com.musicdelux.player.ui.components.SongFilter
import com.musicdelux.player.ui.components.SongRow
import com.musicdelux.player.ui.components.TextInputDialog
import com.musicdelux.player.ui.components.letterIndex
import com.musicdelux.player.ui.songsLabel
import com.musicdelux.player.ui.theme.Palette
import kotlinx.coroutines.launch

private val listBottom = PaddingValues(bottom = 24.dp, end = 22.dp)

@Composable
fun NoMusic() {
    val c = LocalContainer.current
    val scanned by c.repository.hasScanned.collectAsStateWithLifecycle()
    if (!scanned) return
    EmptyState(
        Md.LibraryMusic, "No se encontró música",
        "Copia archivos de audio al teléfono y vuelve a escanear.",
        "Escanear" to { c.repository.rescan() },
    )
}

@Composable
private fun NoMatches(onClear: () -> Unit) {
    EmptyState(Md.FilterListOff, "Nada coincide con el filtro", "Prueba con otro género, artista o álbum.", "Quitar filtros" to onClear)
}

// ------------------------------- Canciones -------------------------------

private enum class SongSort(val label: String) { TITLE("Título"), ARTIST("Artista"), ALBUM("Álbum"), ADDED("Fecha agregada"), DURATION("Duración") }

@Composable
fun SongsPage(filter: SongFilter, onFilter: (SongFilter) -> Unit) {
    val c = LocalContainer.current
    val songs by c.repository.songs.collectAsStateWithLifecycle()
    var sort by rememberSaveable { mutableStateOf(SongSort.TITLE) }
    var desc by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val sorted = remember(songs, sort, desc, filter) {
        val base = filter.apply(songs).let { list ->
            when (sort) {
                SongSort.TITLE -> list
                SongSort.ARTIST -> list.sortedBy { it.displayArtist.lowercase() }
                SongSort.ALBUM -> list.sortedBy { it.displayAlbum.lowercase() }
                SongSort.ADDED -> list.sortedByDescending { it.dateAdded }
                SongSort.DURATION -> list.sortedByDescending { it.duration }
            }
        }
        if (desc) base.reversed() else base
    }
    val index = remember(sorted, sort, desc) {
        when {
            desc -> emptyMap()
            sort == SongSort.TITLE -> letterIndex(sorted, 2) { it.title }
            sort == SongSort.ARTIST -> letterIndex(sorted, 2) { it.displayArtist }
            sort == SongSort.ALBUM -> letterIndex(sorted, 2) { it.displayAlbum }
            else -> emptyMap()
        }
    }
    val state = rememberLazyListState()
    if (songs.isEmpty()) { NoMusic(); return }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(bottom = 96.dp, end = 22.dp)) {
            item {
                CountHeader(songsLabel(sorted.size)) {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Md.Sort, "Ordenar") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            SongSort.entries.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text(s.label + if (s == sort) (if (desc) "  ↑" else "  ↓") else "", color = if (s == sort) Palette.Accent else Palette.TextPrimary) },
                                    onClick = { if (sort == s) desc = !desc else { sort = s; desc = false }; menu = false },
                                )
                            }
                        }
                    }
                    IconButton(onClick = { c.player.playSongs(sorted) }) { Icon(Md.PlayArrow, "Reproducir todo") }
                }
            }
            item { FilterBar(songs, filter, onFilter) }
            if (sorted.isEmpty()) item { NoMatches { onFilter(SongFilter()) } }
            itemsIndexed(sorted, key = { _, s -> s.id }) { i, s -> SongRow(s, onClick = { c.player.playSongs(sorted, i) }) }
        }
        AlphabetScroller(state, index)
        ShuffleFab(Modifier.align(Alignment.BottomEnd).padding(end = 18.dp)) { c.player.shuffleAll(sorted) }
    }
}

@Composable
fun ShuffleFab(modifier: Modifier = Modifier, onClick: () -> Unit) {
    FloatingActionButton(
        onClick = onClick, modifier = modifier.padding(20.dp), shape = CircleShape,
        containerColor = Palette.Accent, contentColor = Color.White,
    ) { Icon(Md.Shuffle, "Aleatorio") }
}

// ------------------------------- Listas -------------------------------

@Composable
fun PlaylistsPage() {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val scope = rememberCoroutineScope()
    val playlists by c.repository.playlists.collectAsStateWithLifecycle()
    val favorites by c.repository.favorites.collectAsStateWithLifecycle()
    val added by c.repository.recentlyAdded.collectAsStateWithLifecycle()
    val recent by c.repository.recentlyPlayed.collectAsStateWithLifecycle()
    val most by c.repository.mostPlayed.collectAsStateWithLifecycle()
    val rulePlaylists by c.repository.rulePlaylists.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var deleting by remember { mutableStateOf<Pair<Long, String>?>(null) }

    val smart = listOf(
        Triple(SmartList.FAVORITES, favorites, Palette.Favorites),
        Triple(SmartList.RECENTLY_ADDED, added, Palette.RecentlyAdded),
        Triple(SmartList.RECENTLY_PLAYED, recent, Palette.RecentlyPlayed),
        Triple(SmartList.MOST_PLAYED, most, Palette.MostPlayed),
    )

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            CountHeader("${playlists.size + 4} listas de reproducción") {
                IconButton(onClick = { creating = true }) { Icon(Md.Add, "Nueva lista") }
            }
        }
        items(smart.chunked(2)) { row ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (kind, list, colors) ->
                    SmartCard(kind.title, list, colors, Modifier.weight(1f)) { actions.navigate(Routes.smart(kind.key)) }
                }
            }
        }
        item { SectionTitle("Listas inteligentes (${rulePlaylists.size})") }
        item {
            CollectionRow(
                "Crear lista inteligente", "Se llena sola con reglas: género, año, reproducciones…",
                leading = { IconTile(Md.Tune, Palette.Accent, Palette.Accent.copy(alpha = 0.15f)) },
                onClick = { actions.editRules(null) },
            )
        }
        items(rulePlaylists, key = { "r${it.id}" }) { p ->
            CollectionRow(
                p.name, songsLabel(p.songs.size) + " · inteligente",
                leading = { ArtworkImage(p.songs.firstOrNull(), Modifier.fillMaxSize(), placeholderIcon = Md.Tune) },
                onClick = { actions.navigate(Routes.rules(p.id)) },
                onMore = {
                    actions.showCollectionMenu(
                        p.name, p.songs,
                        listOf(
                            MenuAction("Editar reglas", Md.Tune) { actions.editRules(p.id) },
                            MenuAction("Eliminar lista inteligente", Md.Delete) { c.repository.deleteRulePlaylist(p.id) },
                        )
                    )
                },
            )
        }
        item { SectionTitle("Mis listas de reproducción (${playlists.size})") }
        item {
            CollectionRow(
                "Crear nueva lista de reproducción", "", leading = { IconTile(Md.Add, Palette.Accent, Palette.Accent.copy(alpha = 0.15f)) },
                onClick = { creating = true },
            )
        }
        items(playlists, key = { it.id }) { p ->
            CollectionRow(
                p.name, songsLabel(p.songs.size),
                leading = { ArtworkImage(p.songs.firstOrNull(), Modifier.fillMaxSize(), placeholderIcon = Md.QueueMusic) },
                onClick = { actions.navigate(Routes.playlist(p.id)) },
                onMore = {
                    actions.showCollectionMenu(
                        p.name, p.songs,
                        listOf(
                            MenuAction("Cambiar nombre", Md.Edit) { renaming = p.id to p.name },
                            MenuAction("Eliminar lista", Md.Delete) { deleting = p.id to p.name },
                        )
                    )
                },
            )
        }
    }

    if (creating) TextInputDialog("Nueva lista", "", "Crear", onDismiss = { creating = false }) { name ->
        scope.launch { c.repository.createPlaylist(name) }
        actions.feedback("Lista \"$name\" creada", Md.QueueMusic)
        creating = false
    }
    renaming?.let { (id, name) ->
        TextInputDialog("Cambiar nombre", name, "Guardar", onDismiss = { renaming = null }) {
            c.repository.renamePlaylist(id, it); renaming = null
        }
    }
    deleting?.let { (id, name) ->
        ConfirmDialog("Eliminar lista", "¿Eliminar \"$name\"? Las canciones no se borran del teléfono.", "Eliminar",
            onDismiss = { deleting = null }) { c.repository.deletePlaylist(id) }
    }
}

@Composable
private fun SmartCard(title: String, songs: List<Song>, colors: List<Color>, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.aspectRatio(1.9f).clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(colors)).clickable(onClick = onClick)
    ) {
        if (songs.isNotEmpty()) {
            ArtworkImage(
                songs.first(),
                Modifier.align(Alignment.BottomEnd).padding(end = 10.dp).size(64.dp)
                    .graphicsLayer { rotationZ = 12f; translationY = 14f },
                RoundedCornerShape(8.dp),
            )
        }
        Column(Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 2)
            Spacer(Modifier.weight(1f))
            Text(songsLabel(songs.size), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f))
        }
    }
}

// ------------------------------- Carpetas -------------------------------

@Composable
fun FoldersPage(filter: SongFilter, onFilter: (SongFilter) -> Unit) {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val songs by c.repository.songs.collectAsStateWithLifecycle()
    val folders by c.repository.folders.collectAsStateWithLifecycle()
    val hidden by c.prefs.hiddenFolders.collectAsStateWithLifecycle()
    val visible = remember(folders, hidden, filter) {
        folders.filter { it.path !in hidden }.mapNotNull { f ->
            if (!filter.isActive) f else filter.apply(f.songs).takeIf { it.isNotEmpty() }?.let { f.copy(songs = it) }
        }
    }
    val index = remember(visible) { letterIndex(visible, 2) { it.name } }
    val state = rememberLazyListState()
    var tree by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var expanded by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(setOf<String>()) }
    val nodes = remember(visible, expanded, tree) { if (tree) flattenTree(buildFolderTree(visible), expanded) else emptyList() }
    if (folders.isEmpty()) { NoMusic(); return }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = listBottom) {
            item {
                CountHeader("${visible.size} carpetas" + if (hidden.isNotEmpty()) " · ${hidden.size} ocultas" else "") {
                    IconButton(onClick = { tree = !tree }) {
                        Icon(if (tree) Md.ViewList else Md.AccountTree, if (tree) "Ver como lista" else "Ver como árbol", tint = Palette.TextSecondary)
                    }
                }
            }
            item { FilterBar(songs, filter, onFilter) }
            if (visible.isEmpty()) item { NoMatches { onFilter(SongFilter()) } }
            if (tree) items(nodes, key = { "t:" + it.node.path }) { (n, depth) ->
                val hasChildren = n.children.isNotEmpty()
                val open = n.path in expanded
                Row(
                    Modifier.fillMaxWidth()
                        .clickable {
                            if (hasChildren) expanded = if (open) expanded - n.path else expanded + n.path
                            else actions.navigate(Routes.folder(n.path))
                        }
                        .padding(start = 8.dp + 18.dp * depth, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                        if (hasChildren) Icon(if (open) Md.KeyboardArrowDown else Md.KeyboardArrowRight, null, tint = Palette.TextSecondary, modifier = Modifier.size(20.dp))
                    }
                    Icon(Md.Folder, null, tint = if (n.own != null) Palette.Accent else Palette.TextSecondary, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(n.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                        Text(
                            songsLabel(n.total.size) + if (n.own != null && hasChildren) " · ${n.own?.songs?.size} aquí" else "",
                            style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary,
                        )
                    }
                    if (n.own != null && hasChildren) IconButton(onClick = { actions.navigate(Routes.folder(n.path)) }) {
                        Icon(Md.Forward, "Abrir carpeta", tint = Palette.TextSecondary)
                    }
                    IconButton(onClick = {
                        actions.showCollectionMenu(
                            n.name, n.total,
                            if (n.own != null) listOf(MenuAction("Ocultar carpeta", Md.VisibilityOff) { c.prefs.setFolderHidden(n.path, true) }) else emptyList(),
                        )
                    }) { Icon(Md.MoreVert, "Opciones", tint = Palette.TextSecondary) }
                }
            }
            if (!tree) items(visible, key = { it.path }) { f ->
                CollectionRow(
                    f.name, "${songsLabel(f.songs.size)} · ${f.path}",
                    leading = { IconTile(Md.Folder, Palette.Accent, Color.Transparent) },
                    onClick = { actions.navigate(Routes.folder(f.path)) },
                    onMore = {
                        actions.showCollectionMenu(
                            f.name, f.songs,
                            listOf(MenuAction("Ocultar carpeta", Md.VisibilityOff) { c.prefs.setFolderHidden(f.path, true) })
                        )
                    },
                )
            }
        }
        if (!tree) AlphabetScroller(state, index)
    }
}

/** Nodo del árbol de carpetas: [own] es la carpeta con música en esa ruta (si la hay). */
private class FolderNode(val path: String, val name: String) {
    var own: Folder? = null
    val children = sortedMapOf<String, FolderNode>(String.CASE_INSENSITIVE_ORDER)
    /** Todas las canciones de esta carpeta y sus subcarpetas. */
    val total: List<Song> by lazy { (own?.songs.orEmpty()) + children.values.flatMap { it.total } }
}

private data class TreeRow(val node: FolderNode, val depth: Int)

/** Arma el árbol desde la carpeta común (p. ej. /storage/emulated/0) y junta las cadenas de una sola hija. */
private fun buildFolderTree(folders: List<Folder>): List<FolderNode> {
    if (folders.isEmpty()) return emptyList()
    val split = folders.map { it.path.trimEnd('/').split('/').filter { p -> p.isNotEmpty() } }
    var common = split.first().size
    for (p in split) {
        var i = 0
        while (i < common && i < p.size && p[i] == split.first()[i]) i++
        common = i
    }
    // Que la raíz común no sea la propia carpeta de una sola entrada.
    if (split.any { it.size == common }) common = (common - 1).coerceAtLeast(0)
    val rootPath = "/" + split.first().take(common).joinToString("/")
    val root = FolderNode(rootPath, "")
    folders.forEachIndexed { idx, f ->
        var node = root
        var path = rootPath.trimEnd('/')
        for (seg in split[idx].drop(common)) {
            path += "/$seg"
            node = node.children.getOrPut(seg) { FolderNode(path, seg) }
        }
        node.own = f
    }
    fun compact(n: FolderNode): FolderNode {
        var cur = n
        // "Música" → "Rock" sin canciones en medio se muestra como "Música/Rock".
        while (cur.own == null && cur.children.size == 1) {
            val only = cur.children.values.first()
            val merged = FolderNode(only.path, if (cur.name.isEmpty()) only.name else cur.name + "/" + only.name)
            merged.own = only.own
            merged.children.putAll(only.children)
            cur = merged
        }
        val out = FolderNode(cur.path, cur.name)
        out.own = cur.own
        cur.children.forEach { (k, v) -> out.children[k] = compact(v) }
        return out
    }
    return root.children.values.map(::compact)
}

private fun flattenTree(roots: List<FolderNode>, expanded: Set<String>): List<TreeRow> {
    val out = ArrayList<TreeRow>()
    fun walk(n: FolderNode, d: Int) {
        out += TreeRow(n, d)
        if (n.path in expanded) n.children.values.forEach { walk(it, d + 1) }
    }
    roots.forEach { walk(it, 0) }
    return out
}

// ------------------------------- Álbumes / Artistas / Géneros -------------------------------

@Composable
fun AlbumsPage(filter: SongFilter, onFilter: (SongFilter) -> Unit) {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val songs by c.repository.songs.collectAsStateWithLifecycle()
    val albums by c.repository.albums.collectAsStateWithLifecycle()
    val recent by c.repository.recentlyPlayed.collectAsStateWithLifecycle()
    val shown = remember(albums, filter) { if (!filter.isActive) albums else albums.filter { a -> a.songs.any { filter.matches(it) } } }
    val recentAlbums = remember(recent, albums, filter) {
        if (filter.isActive) emptyList() else {
            val byId = albums.associateBy { it.id }
            recent.map { it.albumId }.distinct().mapNotNull { byId[it] }.take(15)
        }
    }
    val headers = if (recentAlbums.isNotEmpty()) 5 else 2
    val index = remember(shown, headers) { letterIndex(shown, headers) { it.title } }
    val state = rememberLazyListState()
    if (albums.isEmpty()) { NoMusic(); return }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = listBottom) {
            if (recentAlbums.isNotEmpty()) {
                item { SectionTitle("Reproducciones recientes") }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(recentAlbums, key = { it.id }) { a ->
                            Column(Modifier.width(140.dp).clickable { actions.navigate(Routes.album(a.id)) }) {
                                ArtworkImage(a.cover, Modifier.size(140.dp), RoundedCornerShape(14.dp), Md.Album)
                                Spacer(Modifier.height(8.dp))
                                Text(a.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(a.artist, style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
            item { CountHeader("${shown.size} álbumes") }
            item { FilterBar(songs, filter, onFilter, listOf(FilterDim.GENRE, FilterDim.ARTIST)) }
            if (shown.isEmpty()) item { NoMatches { onFilter(SongFilter()) } }
            items(shown, key = { it.id }) { a ->
                CollectionRow(
                    a.title, "${a.artist} · ${songsLabel(a.songs.size)}",
                    leading = { ArtworkImage(a.cover, Modifier.fillMaxSize(), placeholderIcon = Md.Album) },
                    onClick = { actions.navigate(Routes.album(a.id)) },
                    onMore = { actions.showCollectionMenu(a.title, a.songs, emptyList()) },
                )
            }
        }
        AlphabetScroller(state, index)
    }
}

@Composable
fun ArtistsPage(filter: SongFilter, onFilter: (SongFilter) -> Unit) {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val songs by c.repository.songs.collectAsStateWithLifecycle()
    val artists by c.repository.artists.collectAsStateWithLifecycle()
    val shown = remember(artists, filter) { if (!filter.isActive) artists else artists.filter { a -> a.songs.any { filter.matches(it) } } }
    val index = remember(shown) { letterIndex(shown, 2) { it.name } }
    val state = rememberLazyListState()
    if (artists.isEmpty()) { NoMusic(); return }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = listBottom) {
            item { CountHeader("${shown.size} artistas") }
            item { FilterBar(songs, filter, onFilter, listOf(FilterDim.GENRE, FilterDim.ALBUM)) }
            if (shown.isEmpty()) item { NoMatches { onFilter(SongFilter()) } }
            items(shown, key = { it.name }) { a ->
                CollectionRow(
                    a.name, "${a.albumCount} ${if (a.albumCount == 1) "álbum" else "álbumes"} · ${songsLabel(a.songs.size)}",
                    leading = { ArtistImage(a.name, a.cover, Modifier.fillMaxSize()) },
                    onClick = { actions.navigate(Routes.artist(a.name)) },
                    onMore = {
                        actions.showCollectionMenu(a.name, a.songs, listOf(
                            MenuAction("Cambiar imagen del artista", Md.Person) { actions.pickArtistImage(a.name, a.cover) },
                        ))
                    },
                )
            }
        }
        AlphabetScroller(state, index)
    }
}

@Composable
fun GenresPage(filter: SongFilter, onFilter: (SongFilter) -> Unit) {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val songs by c.repository.songs.collectAsStateWithLifecycle()
    val genres by c.repository.genres.collectAsStateWithLifecycle()
    val shown = remember(genres, filter) { if (!filter.isActive) genres else genres.filter { g -> g.songs.any { filter.matches(it) } } }
    val index = remember(shown) { letterIndex(shown, 2) { it.name } }
    val state = rememberLazyListState()
    if (genres.isEmpty()) { NoMusic(); return }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = listBottom) {
            item { CountHeader("${shown.size} géneros") }
            item { FilterBar(songs, filter, onFilter, listOf(FilterDim.ARTIST, FilterDim.ALBUM)) }
            if (shown.isEmpty()) item { NoMatches { onFilter(SongFilter()) } }
            items(shown, key = { it.name }) { g ->
                CollectionRow(
                    g.name, songsLabel(g.songs.size),
                    leading = { IconTile(Md.Category, Palette.TextSecondary) },
                    onClick = { actions.navigate(Routes.genre(g.name)) },
                    onMore = { actions.showCollectionMenu(g.name, g.songs, emptyList()) },
                )
            }
        }
        AlphabetScroller(state, index)
    }
}
