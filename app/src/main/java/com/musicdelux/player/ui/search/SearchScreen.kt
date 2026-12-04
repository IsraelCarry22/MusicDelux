package com.musicdelux.player.ui.search

import com.musicdelux.player.ui.theme.Md
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.Routes
import com.musicdelux.player.ui.components.ArtworkImage
import com.musicdelux.player.ui.components.CollectionRow
import com.musicdelux.player.ui.components.EmptyState
import com.musicdelux.player.ui.components.LocalActions
import com.musicdelux.player.ui.components.SectionTitle
import com.musicdelux.player.ui.components.SongRow
import com.musicdelux.player.ui.normalized
import com.musicdelux.player.ui.songsLabel
import com.musicdelux.player.ui.theme.Palette

@Composable
fun SearchScreen() {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val songs by c.repository.songs.collectAsStateWithLifecycle()
    val albums by c.repository.albums.collectAsStateWithLifecycle()
    val artists by c.repository.artists.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    val q = query.trim().normalized()
    val songResults = remember(q, songs) {
        if (q.isEmpty()) emptyList() else songs.filter {
            it.title.normalized().contains(q) || it.displayArtist.normalized().contains(q) || it.displayAlbum.normalized().contains(q)
        }.take(100)
    }
    val albumResults = remember(q, albums) { if (q.isEmpty()) emptyList() else albums.filter { it.title.normalized().contains(q) }.take(20) }
    val artistResults = remember(q, artists) { if (q.isEmpty()) emptyList() else artists.filter { it.name.normalized().contains(q) }.take(20) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = actions.back) { Icon(Md.ArrowBack, "Atrás") }
            TextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("Canciones, artistas, álbumes…") },
                leadingIcon = { Icon(Md.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Md.Close, "Borrar") } },
                shape = RoundedCornerShape(50),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Palette.SurfaceHigh, unfocusedContainerColor = Palette.SurfaceHigh,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, cursorColor = Palette.Accent,
                ),
                modifier = Modifier.weight(1f).padding(end = 12.dp).focusRequester(focus),
            )
        }

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (q.isNotEmpty() && songResults.isEmpty() && albumResults.isEmpty() && artistResults.isEmpty()) {
                item { EmptyState(Md.Search, "Sin resultados", "Prueba con otro nombre.") }
            }
            if (artistResults.isNotEmpty()) {
                item { SectionTitle("Artistas") }
                items(artistResults, key = { "ar" + it.name }) { a ->
                    CollectionRow(a.name, songsLabel(a.songs.size),
                        leading = { ArtworkImage(a.cover, Modifier.fillMaxSize(), CircleShape, Md.Person) },
                        onClick = { actions.navigate(Routes.artist(a.name)) })
                }
            }
            if (albumResults.isNotEmpty()) {
                item { SectionTitle("Álbumes") }
                items(albumResults, key = { "al" + it.id }) { a ->
                    CollectionRow(a.title, a.artist,
                        leading = { ArtworkImage(a.cover, Modifier.fillMaxSize(), placeholderIcon = Md.Album) },
                        onClick = { actions.navigate(Routes.album(a.id)) })
                }
            }
            if (songResults.isNotEmpty()) {
                item { SectionTitle("Canciones") }
                itemsIndexed(songResults, key = { _, s -> "s" + s.id }) { i, s ->
                    SongRow(s, onClick = { c.player.playSongs(songResults, i) })
                }
            }
        }
    }
}
