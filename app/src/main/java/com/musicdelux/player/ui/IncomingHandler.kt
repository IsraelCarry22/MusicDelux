package com.musicdelux.player.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.musicdelux.player.IncomingIntents
import com.musicdelux.player.data.Song
import com.musicdelux.player.ui.components.LocalActions
import com.musicdelux.player.ui.theme.Md
import com.musicdelux.player.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed class Shared {
    data class Image(val bytes: ByteArray, val uri: Uri) : Shared()
    data class Text(val text: String) : Shared()
}

/**
 * Lo que llega desde fuera de la app:
 * - "Compartir" una imagen → portada de la canción/álbum que suena o foto del artista.
 * - "Compartir" un texto → letra de la canción que suena.
 * - Accesos directos del icono: Continuar, Todo en aleatorio, Favoritas.
 */
@Composable
fun IncomingHandler() {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val incoming by IncomingIntents.pending.collectAsStateWithLifecycle()
    val current by c.player.currentSong.collectAsStateWithLifecycle()
    var shared by remember { mutableStateOf<Shared?>(null) }

    LaunchedEffect(incoming) {
        val intent = incoming ?: return@LaunchedEffect
        IncomingIntents.pending.value = null
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val type = intent.type.orEmpty()
                if (type.startsWith("image/")) {
                    @Suppress("DEPRECATION")
                    val uri = (intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)) ?: return@LaunchedEffect
                    val bytes = withContext(Dispatchers.IO) {
                        runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
                    }
                    if (bytes == null) actions.feedback("No se pudo leer la imagen", Md.Error)
                    else shared = Shared.Image(bytes, uri)
                } else {
                    val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
                    if (text.length < 20) actions.feedback("El texto es muy corto para ser una letra", Md.Lyrics)
                    else shared = Shared.Text(text)
                }
            }
            else -> {
                c.repository.hasScanned.first { it }
                val songs = c.repository.songs.value
                when (intent.action) {
                    "com.musicdelux.player.RESUME" -> { c.player.resume(); actions.openPlayer() }
                    "com.musicdelux.player.SHUFFLE_ALL" ->
                        if (songs.isEmpty()) actions.feedback("No hay canciones", Md.MusicNote) else c.player.shuffleAll(songs)
                    "com.musicdelux.player.FAVORITES" -> {
                        val favs = c.repository.favorites.first { true }
                        if (favs.isEmpty()) actions.feedback("Aún no tienes favoritas", Md.FavoriteBorder) else c.player.playSongs(favs, 0, shuffle = null)
                    }
                }
            }
        }
    }

    val s = shared ?: return
    val song = current
    fun done(msg: String, icon: androidx.compose.ui.graphics.vector.ImageVector) { shared = null; actions.feedback(msg, icon) }

    AlertDialog(
        onDismissRequest = { shared = null },
        containerColor = Palette.Surface,
        title = { Text(if (s is Shared.Image) "Usar imagen compartida" else "Guardar como letra") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (s) {
                    is Shared.Image -> AsyncImage(s.bytes, null, Modifier.size(160.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                    is Shared.Text -> Text(
                        s.text, Modifier.fillMaxWidth().heightIn(max = 180.dp).verticalScroll(rememberScrollState()),
                        fontSize = 12.sp, color = Palette.TextSecondary,
                    )
                }
                Text(
                    if (song == null) "Reproduce primero una canción para asignársela."
                    else "Canción actual: ${song.title} · ${song.displayArtist}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            if (song != null) Column(horizontalAlignment = Alignment.End) {
                when (s) {
                    is Shared.Image -> {
                        TextButton(onClick = {
                            scope.launch {
                                val r = c.covers.applyBytes(s.bytes, listOf(song), "share_${song.id}", minPx = 100)
                                done(if (r != null) "Portada aplicada" else "No se pudo usar esa imagen", Md.Image)
                            }
                        }) { Text("Portada de esta canción", color = Palette.Accent) }
                        if (song.album.isNotBlank() && song.album != "<unknown>") TextButton(onClick = {
                            scope.launch {
                                val album = c.repository.songs.value.filter { it.albumId == song.albumId }.ifEmpty { listOf(song) }
                                val r = c.covers.applyBytes(s.bytes, album, "share_a${song.albumId}", minPx = 100)
                                done(if (r != null) "Portada aplicada a ${album.size} canciones" else "No se pudo usar esa imagen", Md.Image)
                            }
                        }) { Text("Portada de todo el álbum", color = Palette.Accent) }
                        TextButton(onClick = {
                            scope.launch {
                                val r = c.artistImages.setFromBytes(song.displayArtist, s.bytes, minPx = 100)
                                done(if (r != null) "Foto de ${song.displayArtist} actualizada" else "No se pudo usar esa imagen", Md.Person)
                            }
                        }) { Text("Foto de ${song.displayArtist}", color = Palette.Accent) }
                    }
                    is Shared.Text -> TextButton(onClick = {
                        scope.launch {
                            c.lyrics.save(song, s.text)
                            done("Letra guardada", Md.Lyrics)
                        }
                    }) { Text("Guardar letra", color = Palette.Accent) }
                }
            }
        },
        dismissButton = { TextButton(onClick = { shared = null }) { Text("Cancelar") } },
    )
}

@Suppress("unused")
private fun Song.label() = "$title · $displayArtist"
