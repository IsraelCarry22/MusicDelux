package com.musicdelux.player.ui.components

import com.musicdelux.player.ui.theme.Md
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicdelux.player.data.Song
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.Routes
import com.musicdelux.player.ui.formatTime
import com.musicdelux.player.ui.songsLabel
import com.musicdelux.player.ui.theme.Palette
import kotlinx.coroutines.launch

@Composable
fun MenuItem(icon: ImageVector, label: String, tint: androidx.compose.ui.graphics.Color = Palette.TextPrimary, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint)
        Spacer(Modifier.width(20.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

@Composable
private fun SheetHeader(song: Song?, title: String, subtitle: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        ArtworkImage(song, Modifier.size(56.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    HorizontalDivider(Modifier.padding(vertical = 8.dp), color = Palette.SurfaceHigh)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionMenuSheet(title: String, songs: List<Song>, extra: List<MenuAction>, onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun close(then: () -> Unit) {
        scope.launch { state.hide() }.invokeOnCompletion { onDismiss(); then() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = Palette.Surface) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState())) {
            SheetHeader(songs.firstOrNull(), title, songsLabel(songs.size))
            MenuItem(Md.PlayArrow, "Reproducir") { close { c.player.playSongs(songs) } }
            MenuItem(Md.Shuffle, "Aleatorio") { close { c.player.shuffleAll(songs) } }
            MenuItem(Md.PlaylistPlay, "Reproducir siguiente") {
                close { c.player.playNext(songs); actions.feedback("${songsLabel(songs.size)} sonarán a continuación", Md.PlaylistPlay) }
            }
            MenuItem(Md.QueueMusic, "Añadir a la cola") {
                close { c.player.addToQueue(songs); actions.feedback("${songsLabel(songs.size)} añadidas a la cola", Md.QueueMusic) }
            }
            MenuItem(Md.PlaylistAdd, "Añadir a lista de reproducción") { close { actions.addToPlaylist(songs) } }
            extra.forEach { a -> MenuItem(a.icon, a.label) { close(a.onClick) } }
        }
    }
}

@Composable
fun AddToPlaylistDialog(songs: List<Song>, onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val playlists by c.repository.playlists.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var creating by remember { mutableStateOf(false) }

    if (creating) {
        TextInputDialog("Nueva lista", "", "Crear", onDismiss = onDismiss) { name ->
            scope.launch { c.repository.createPlaylist(name, songs) }
            actions.feedback("Lista \"$name\" creada", Md.PlaylistAdd)
            onDismiss()
        }
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Surface,
        title = { Text("Añadir a lista") },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                item {
                    Row(
                        Modifier.fillMaxWidth().clickable { creating = true }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Md.Add, null, tint = Palette.Accent)
                        Spacer(Modifier.width(14.dp))
                        Text("Crear nueva lista", color = Palette.Accent, style = MaterialTheme.typography.titleMedium)
                    }
                }
                items(playlists, key = { it.id }) { p ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            scope.launch { c.repository.addToPlaylist(p.id, songs) }
                            actions.feedback(
                                if (songs.size == 1) "Añadida a ${p.name}" else "${songsLabel(songs.size)} añadidas a ${p.name}",
                                Md.PlaylistAdd,
                            )
                            onDismiss()
                        }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtworkImage(p.songs.firstOrNull(), Modifier.size(44.dp), placeholderIcon = Md.QueueMusic)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(p.name, style = MaterialTheme.typography.titleMedium)
                            Text(songsLabel(p.songs.size), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
    )
}

@Composable
fun TextInputDialog(
    title: String,
    initial: String,
    confirmText: String,
    onDismiss: () -> Unit,
    singleLine: Boolean = true,
    onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Surface,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it }, singleLine = singleLine,
                modifier = Modifier.fillMaxWidth().then(if (singleLine) Modifier else Modifier.heightIn(min = 200.dp, max = 360.dp)),
            )
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = { onConfirm(text.trim()) }) { Text(confirmText) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun ConfirmDialog(title: String, message: String, confirmText: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Surface,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirmText, color = Palette.AccentDeep) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

