package com.musicdelux.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.musicdelux.player.data.CoverCandidate
import com.musicdelux.player.data.CoverSearch
import com.musicdelux.player.data.Song
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.theme.Md
import com.musicdelux.player.ui.theme.Palette
import com.musicdelux.player.ui.web.WebRequest
import kotlinx.coroutines.launch

/**
 * Selector de portada: opciones de iTunes y Deezer con su resolución, galería o navegador.
 * Se puede aplicar a la canción o a todo su álbum.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoverPickerSheet(song: Song, onGallery: (List<Song>) -> Unit, onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val scope = rememberCoroutineScope()
    val online by c.network.online.collectAsStateWithLifecycle()
    val enabled by c.prefs.onlineCovers.collectAsStateWithLifecycle()
    val albums by c.repository.albums.collectAsStateWithLifecycle()

    val hasAlbum = song.album.isNotBlank() && song.album != "<unknown>"
    val albumSongs = remember(albums, song) {
        if (hasAlbum) albums.firstOrNull { it.id == song.albumId }?.songs.orEmpty() else emptyList()
    }
    var wholeAlbum by remember { mutableStateOf(albumSongs.size > 1) }
    val targets = if (wholeAlbum && albumSongs.size > 1) albumSongs else listOf(song)

    val initialQuery = remember(song) { "${song.displayArtist} ${if (hasAlbum) song.displayAlbum else song.title}" }
    var query by remember { mutableStateOf(initialQuery) }
    var submitted by remember { mutableStateOf(initialQuery) }
    var results by remember { mutableStateOf<List<CoverCandidate>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var applying by remember { mutableStateOf<CoverCandidate?>(null) }

    LaunchedEffect(submitted, online, enabled) {
        if (!c.network.coversAllowed()) { results = null; return@LaunchedEffect }
        loading = true
        results = CoverSearch.search(submitted)
        loading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Palette.Surface,
    ) {
        Column(Modifier.fillMaxHeight(0.9f).navigationBarsPadding().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtworkImage(song, Modifier.size(56.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Cambiar portada", style = MaterialTheme.typography.titleLarge)
                    Text("${song.title} · ${song.displayArtist}", style = MaterialTheme.typography.bodySmall,
                        color = Palette.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (albumSongs.size > 1) {
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Palette.Accent.copy(alpha = 0.2f), selectedLabelColor = Palette.TextPrimary,
                    )
                    FilterChip(!wholeAlbum, { wholeAlbum = false }, { Text("Solo esta canción") }, colors = colors)
                    FilterChip(wholeAlbum, { wholeAlbum = true }, { Text("Todo el álbum (${albumSongs.size})") }, colors = colors)
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftButton("Galería", Modifier.weight(1f), Md.Image) { onGallery(targets) }
                SoftButton("Buscar en la web", Modifier.weight(1f), Md.Language) {
                    onDismiss()
                    actions.openWeb(WebRequest.cover(submitted, targets))
                }
            }
            OutlinedTextField(
                query, { query = it },
                Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("Artista y álbum") },
                trailingIcon = { IconButton(onClick = { submitted = query }) { Icon(Md.Search, "Buscar") } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submitted = query }),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Accent, cursorColor = Palette.Accent),
            )
            Spacer(Modifier.height(10.dp))

            Box(Modifier.fillMaxSize()) {
                when {
                    !enabled -> Message("Las portadas en línea están desactivadas en Ajustes. Puedes elegir una de la galería.")
                    !online -> Message("Sin conexión. Puedes elegir una portada de la galería, o volver a intentarlo cuando tengas Internet.")
                    loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Palette.Accent)
                    results.isNullOrEmpty() -> Message("No se encontraron portadas. Prueba con otras palabras o busca en la web.")
                    else -> LazyVerticalGrid(GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(results.orEmpty()) { cand ->
                            Column(Modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = applying == null) {
                                applying = cand
                                scope.launch {
                                    val ok = c.covers.apply(cand, targets, "pick_${song.albumId}_${song.id}")
                                    applying = null
                                    actions.feedback(
                                        if (ok) (if (targets.size > 1) "Portada aplicada a ${targets.size} canciones" else "Portada actualizada")
                                        else "No se pudo descargar esa portada", Md.Image,
                                    )
                                    if (ok) onDismiss()
                                }
                            }) {
                                Box {
                                    AsyncImage(
                                        cand.thumbUrl, cand.album,
                                        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(Palette.SurfaceHigh),
                                        contentScale = ContentScale.Crop,
                                    )
                                    if (applying == cand) {
                                        Box(Modifier.matchParentSize().clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
                                            CircularProgressIndicator(Modifier.size(28.dp), color = Color.White, strokeWidth = 2.dp)
                                        }
                                    }
                                    Text(
                                        cand.source, Modifier.align(Alignment.TopStart).padding(4.dp)
                                            .clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 5.dp, vertical = 1.dp),
                                        color = Color.White, fontSize = 10.sp,
                                    )
                                }
                                Text(cand.sizeLabel, fontSize = 11.sp, color = Palette.Accent, modifier = Modifier.padding(top = 3.dp))
                                Text(cand.album.ifBlank { cand.track }, fontSize = 11.sp, color = Palette.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(cand.artist, fontSize = 10.sp, color = Palette.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(24.dp), color = Palette.TextSecondary, style = MaterialTheme.typography.bodyMedium,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}
