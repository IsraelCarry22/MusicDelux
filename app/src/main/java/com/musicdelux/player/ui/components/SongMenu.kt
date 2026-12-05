package com.musicdelux.player.ui.components

import com.musicdelux.player.ui.theme.Md
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicdelux.player.data.Song
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.Routes
import com.musicdelux.player.ui.formatTime
import com.musicdelux.player.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SheetColor: Color get() = Palette.Surface
private val Danger = Color(0xFFFF4D4D)

// ============================ Menú de canción ============================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongMenuSheet(song: Song, playlistId: Long?, onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val context = LocalContext.current
    val favs by c.repository.favoriteIds.collectAsStateWithLifecycle()
    val isFav = song.id in favs
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close(then: () -> Unit) {
        scope.launch { state.hide() }.invokeOnCompletion { onDismiss(); then() }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = SheetColor) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState())) {
            // Encabezado
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ArtworkImage(song, Modifier.size(64.dp), RoundedCornerShape(8.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        song.displayArtist, style = MaterialTheme.typography.bodyMedium, color = Palette.TextSecondary,
                        textDecoration = TextDecoration.Underline, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable { close { actions.navigate(Routes.artist(song.displayArtist)) } },
                    )
                }
                IconButton(onClick = { close { actions.showDetails(song) } }) { Icon(Md.Info, "Detalles") }
                IconButton(onClick = { close { shareSong(context, song) } }) { Icon(Md.OpenInNew, "Compartir") }
            }

            // Acciones rápidas
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                QuickAction(Md.NotificationsNone, "Establecer como tono de llamada", Modifier.weight(1f)) { close { actions.setRingtone(song) } }
                QuickAction(Md.Image, "Cambiar portada", Modifier.weight(1f)) { close { actions.pickCover(song) } }
                QuickAction(Md.LocalOffer, "Editar etiquetas", Modifier.weight(1f)) { close { actions.editTags(song) } }
            }
            Spacer(Modifier.height(4.dp))

            MenuItem(Md.PlaylistPlay, "Reproducir siguiente") {
                close { c.player.playNext(listOf(song)); actions.feedback("Sonará a continuación", Md.PlaylistPlay) }
            }
            MenuItem(Md.QueueMusic, "Añadir a la cola") {
                close { c.player.addToQueue(listOf(song)); actions.feedback("Añadida a la cola", Md.QueueMusic) }
            }
            MenuItem(Md.PlaylistAdd, "Añadir a lista de reproducción") { close { actions.addToPlaylist(listOf(song)) } }
            MenuItem(
                if (isFav) Md.Favorite else Md.FavoriteBorder,
                if (isFav) "Quitar de favoritos" else "Añadir a favoritos",
                tint = if (isFav) Color(0xFFFF3B4E) else Palette.TextPrimary,
            ) {
                c.repository.toggleFavorite(song.id)
                actions.feedback(if (isFav) "Quitada de favoritos" else "Añadida a favoritos", if (isFav) Md.FavoriteBorder else Md.Favorite)
            }
            MenuItem(Md.Headphones, "Modo karaoke") {
                close { if (c.player.currentSong.value?.id != song.id) c.player.playSongs(listOf(song), open = false); actions.openKaraoke() }
            }
            if (song.editVersion > 0) MenuItem(Md.LocalOffer, "Guardar etiquetas en el archivo") { close { actions.writeTags(listOf(song)) } }
            MenuItem(Md.Album, "Ir a álbum") { close { actions.navigate(Routes.album(song.albumId)) } }
            MenuItem(Md.Person, "Ir al artista") { close { actions.navigate(Routes.artist(song.displayArtist)) } }
            if (playlistId != null) {
                MenuItem(Md.RemoveCircleOutline, "Quitar de esta lista") {
                    close { c.repository.removeFromPlaylist(playlistId, song.id) }
                }
            }

            HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), color = Palette.TextPrimary.copy(alpha = 0.08f))
            MenuItem(Md.Speed, "Velocidad de reproducción") { close { actions.openSpeed() } }
            MenuItem(Md.Timer, "Temporizador de apagado") { close { actions.openTimer() } }
            MenuItem(Md.Tune, "Configuración de reproducción") { close { actions.navigate(Routes.SETTINGS) } }

            Spacer(Modifier.height(10.dp))
            MenuItem(Md.DeleteOutline, "Eliminar del dispositivo", tint = Danger) { close { actions.deleteSongs(listOf(song)) } }

            VolumeRow()
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(50)).background(Palette.TextPrimary.copy(alpha = 0.08f)).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, modifier = Modifier.size(24.dp)) }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 13.sp, lineHeight = 16.sp, textAlign = TextAlign.Center, color = Palette.TextPrimary.copy(alpha = 0.9f))
    }
}

/** Volumen multimedia del sistema. */
@Composable
private fun VolumeRow() {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Md.VolumeDown, null, tint = Palette.TextSecondary)
        Slider(
            value = volume,
            onValueChange = {
                volume = it
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, it.toInt(), 0)
            },
            valueRange = 0f..max.toFloat(),
            colors = SliderDefaults.colors(thumbColor = Palette.TextPrimary, activeTrackColor = Danger, inactiveTrackColor = Palette.TextPrimary.copy(alpha = 0.2f)),
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        Icon(Md.VolumeUp, null, tint = Palette.TextSecondary)
    }
}

fun shareSong(context: Context, song: Song) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = song.mimeType ?: "audio/*"
        putExtra(Intent.EXTRA_STREAM, song.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Compartir canción").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

// ============================ Detalles ============================

private fun formatName(song: Song): String {
    val ext = song.path.substringAfterLast('.', "").lowercase()
    val codec = when (song.mimeType?.lowercase()) {
        "audio/mpeg" -> "MPEG"
        "audio/flac", "audio/x-flac" -> "FLAC"
        "audio/mp4", "audio/x-m4a", "audio/aac", "audio/mp4a-latm" -> "AAC"
        "audio/ogg", "application/ogg", "audio/vorbis" -> "Vorbis"
        "audio/opus" -> "Opus"
        "audio/wav", "audio/x-wav" -> "PCM"
        else -> song.mimeType ?: "?"
    }
    return if (ext.isNotEmpty()) "$ext ($codec)" else codec
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongDetailsSheet(song: Song, onEdit: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var bitrate by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(song.id) {
        bitrate = withContext(Dispatchers.IO) {
            runCatching {
                val mmr = MediaMetadataRetriever()
                try {
                    mmr.setDataSource(context, song.uri)
                    mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.let { "${it / 1000} kbps" }
                } finally { mmr.release() }
            }.getOrNull()
        }
    }
    val unknown = "<desconocido>"
    val rows = listOf(
        "Título" to song.title,
        "Formato" to formatName(song),
        "Tamaño" to "%.1f MB".format(song.size / 1_048_576.0),
        "Duración" to formatTime(song.duration),
        "Tasa de bits" to (bitrate ?: "…"),
        "Álbum" to song.displayAlbum,
        "Artista" to song.displayArtist,
        "Género" to (song.genre ?: unknown),
        "Número de pista" to (if (song.track > 0) song.track.toString() else unknown),
        "Año" to (if (song.year > 0) song.year.toString() else unknown),
        "Hora añadida" to SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(song.dateAdded * 1000)),
        "Ruta" to song.path,
    )

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SheetColor) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp)) {
            Text("Detalles", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 12.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                rows.forEach { (k, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(k, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(0.42f))
                        Text(v, color = Palette.TextSecondary, fontSize = 15.sp, modifier = Modifier.weight(0.58f))
                    }
                }
                if (song.editVersion > 0) {
                    Text(
                        "Algunos datos fueron editados en Music Delux.", color = Palette.Accent, fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Button(
                    onClick = onEdit, modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.TextPrimary.copy(alpha = 0.1f), contentColor = Palette.TextPrimary),
                ) { Text("EDITAR", fontWeight = FontWeight.Bold) }
                Button(
                    onClick = onDismiss, modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Accent, contentColor = Color.White),
                ) { Text("ACEPTAR", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

// ============================ Editar etiquetas ============================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTagsSheet(song: Song, onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val scope = rememberCoroutineScope()
    fun clean(v: String?) = if (v.isNullOrBlank() || v == "<unknown>") "" else v

    // Escucha la versión más reciente (p. ej. si cambia la portada mientras se edita).
    val byId by c.repository.songsById.collectAsStateWithLifecycle()
    val live = byId[song.id] ?: song
    var title by remember { mutableStateOf(clean(song.title)) }
    var artist by remember { mutableStateOf(clean(song.artist)) }
    var album by remember { mutableStateOf(clean(song.album)) }
    var genre by remember { mutableStateOf(clean(song.genre)) }
    var year by remember { mutableStateOf(if (song.year > 0) song.year.toString() else "") }
    var track by remember { mutableStateOf(if (song.track > 0) song.track.toString() else "") }
    var toFile by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Palette.Accent, cursorColor = Palette.Accent, focusedLabelColor = Palette.Accent,
        unfocusedBorderColor = Palette.TextPrimary.copy(alpha = 0.2f),
    )

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = SheetColor) {
        Column(Modifier.navigationBarsPadding().imePadding().padding(horizontal = 20.dp)) {
            Text("Editar etiquetas", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Los cambios se guardan en Music Delux. Activa la opción de abajo para escribirlos también dentro del archivo.",
                style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary,
            )
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ArtworkImage(live, Modifier.size(84.dp), RoundedCornerShape(10.dp))
                    Spacer(Modifier.width(14.dp))
                    Column {
                        TextButton(onClick = { actions.pickCover(song) }) { Text("Cambiar portada", color = Palette.Accent) }
                        if (live.coverPath != null) TextButton(onClick = { scope.launch { c.repository.removeCustomCover(song.id) } }) {
                            Text("Quitar portada personalizada", color = Palette.TextSecondary)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                TagLookup(song) { m ->
                    title = m.title
                    artist = m.artist
                    if (m.album.isNotBlank()) album = m.album
                    if (m.genre.isNotBlank()) genre = m.genre
                    if (m.year > 0) year = m.year.toString()
                    if (m.track > 0) track = m.track.toString()
                    actions.feedback("Datos de ${m.source} aplicados · revisa y toca Guardar", Md.LocalOffer)
                }
                OutlinedTextField(title, { title = it }, label = { Text("Título") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(artist, { artist = it }, label = { Text("Artista") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(album, { album = it }, label = { Text("Álbum") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(genre, { genre = it }, label = { Text("Género") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        year, { year = it.filter(Char::isDigit).take(4) }, label = { Text("Año") }, singleLine = true, colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        track, { track = it.filter(Char::isDigit).take(3) }, label = { Text("Pista") }, singleLine = true, colors = fieldColors,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    Modifier.fillMaxWidth().clickable { toFile = !toFile }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Checkbox(toFile, { toFile = it },
                        colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = Palette.Accent))
                    Column {
                        Text("Guardar también dentro del archivo")
                        Text("Se verá igual en cualquier reproductor (MP3, FLAC, M4A, OGG…).", fontSize = 12.sp, color = Palette.TextSecondary)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = {
                    scope.launch { c.repository.resetTags(song.id) }
                    actions.feedback("Etiquetas originales restauradas", Md.LocalOffer)
                    onDismiss()
                }) { Text("Restablecer", color = Palette.TextSecondary) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Cancelar") }
                Button(
                    enabled = title.isNotBlank(),
                    onClick = {
                        scope.launch {
                            c.repository.saveTags(song.id, title, artist, album, genre, year.toIntOrNull(), track.toIntOrNull())
                        }
                        if (toFile) {
                            val y = year.toIntOrNull() ?: 0
                            val t = track.toIntOrNull() ?: 0
                            actions.writeTags(listOf(live.copy(
                                title = title.trim(), artist = artist.trim(), album = album.trim(),
                                genre = genre.trim().ifBlank { null }, year = y, track = t,
                            )))
                        }
                        actions.feedback("Etiquetas guardadas", Md.LocalOffer)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.Accent, contentColor = Color.White),
                ) { Text("Guardar", fontWeight = FontWeight.Bold) }
            }
        }
    }
}


/**
 * "Autocompletar en línea": busca la canción en iTunes y Deezer (por etiquetas o por el nombre del
 * archivo si no las tiene) y rellena título, artista, álbum, género, año y pista con un toque.
 */
@Composable
private fun TagLookup(song: Song, onPick: (com.musicdelux.player.data.TagMatch) -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf(com.musicdelux.player.data.TagSearch.defaultQuery(song)) }
    var results by remember { mutableStateOf<List<com.musicdelux.player.data.TagMatch>?>(null) }
    var loading by remember { mutableStateOf(false) }
    fun run() {
        if (!c.network.online.value) { results = emptyList(); return }
        loading = true
        scope.launch {
            results = com.musicdelux.player.data.TagSearch.search(query, song)
            loading = false
        }
    }
    if (!open) {
        SoftButton("Autocompletar / reconocer en línea", Modifier.fillMaxWidth(), Md.Search) { open = true; run() }
        return
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Palette.TextPrimary.copy(alpha = 0.05f)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("Buscar (artista, título o nombre del archivo)") },
            trailingIcon = { IconButton(onClick = { run() }) { Icon(Md.Search, "Buscar") } },
            keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { run() }),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Accent, cursorColor = Palette.Accent),
        )
        when {
            loading -> androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth(), color = Palette.Accent)
            !c.network.online.value -> Text("Sin conexión a Internet", fontSize = 13.sp, color = Palette.TextSecondary)
            results?.isEmpty() == true -> Text("Sin resultados. Prueba escribiendo el artista y el título.", fontSize = 13.sp, color = Palette.TextSecondary)
        }
        results.orEmpty().forEach { m ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onPick(m); open = false }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                coil.compose.AsyncImage(
                    m.thumbUrl, null, Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)).background(Palette.SurfaceHigh),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, fontSize = 14.sp)
                    Text(
                        listOf(m.artist, m.album, m.year.takeIf { it > 0 }?.toString().orEmpty()).filter { it.isNotBlank() }.joinToString(" · "),
                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, fontSize = 12.sp, color = Palette.TextSecondary,
                    )
                }
                val dur = m.durationMs / 1000
                Column(horizontalAlignment = Alignment.End) {
                    Text("%d:%02d".format(dur / 60, dur % 60), fontSize = 11.sp, color = Palette.TextSecondary)
                    if (m.score >= 0.75f) Text("Coincide", fontSize = 10.sp, color = Palette.Accent)
                }
            }
        }
        TextButton(onClick = { open = false }) { Text("Cerrar búsqueda", color = Palette.TextSecondary) }
    }
}
