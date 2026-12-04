package com.musicdelux.player.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicdelux.player.data.Song
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.components.AccentButton
import com.musicdelux.player.ui.components.ArtworkImage
import com.musicdelux.player.ui.components.EmptyState
import com.musicdelux.player.ui.components.LocalActions
import com.musicdelux.player.ui.components.SimpleTopBar
import com.musicdelux.player.ui.formatTime
import com.musicdelux.player.ui.theme.Md
import com.musicdelux.player.ui.theme.Palette

private val QUALITY = listOf("flac", "wav", "alac", "m4a", "ogg", "opus", "mp3")

/** La mejor copia de un grupo: formato sin pérdida primero, luego la más pesada. */
private fun best(group: List<Song>): Song = group.maxWith(
    compareBy<Song> { s -> QUALITY.size - QUALITY.indexOf(s.path.substringAfterLast('.').lowercase()).let { if (it < 0) QUALITY.size else it } }
        .thenBy { it.size }
)

@Composable
fun DuplicatesScreen() {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val songs by c.repository.songsById.collectAsStateWithLifecycle()
    val groups = remember(songs) { c.repository.duplicateGroups() }
    val selected = remember(groups) {
        mutableStateListOf<Long>().apply { groups.forEach { g -> val keep = best(g); addAll(g.filter { it.id != keep.id }.map { it.id }) } }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        SimpleTopBar("Canciones duplicadas", onBack = actions.back)
        if (groups.isEmpty()) {
            EmptyState(Md.Album, "Sin duplicados", "No encontramos canciones repetidas en tu biblioteca.")
            return@Column
        }
        Text(
            "${groups.size} canciones aparecen más de una vez. Marcamos las copias de menor calidad; revisa antes de borrar.",
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(groups, key = { it.first().id }) { g ->
                Column(
                    Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(Palette.Surface).padding(vertical = 6.dp)
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        ArtworkImage(g.first(), Modifier.size(44.dp), RoundedCornerShape(8.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(g.first().title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${g.first().displayArtist} · ${g.size} copias", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    g.forEach { s ->
                        val checked = s.id in selected
                        Row(
                            Modifier.fillMaxWidth().clickable { if (checked) selected.remove(s.id) else selected.add(s.id) }
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked, { if (it) selected.add(s.id) else selected.remove(s.id) },
                                colors = CheckboxDefaults.colors(checkedColor = Color(0xFFFF4D4D)))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "${s.path.substringAfterLast('.').uppercase()} · %.1f MB · ${formatTime(s.duration)}".format(s.size / 1_048_576.0) +
                                        if (s == best(g)) " · mejor calidad" else "",
                                    fontSize = 14.sp, color = if (s == best(g)) Palette.Accent else Palette.TextPrimary,
                                )
                                Text(s.folderPath, fontSize = 12.sp, color = Palette.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
            AccentButton(
                if (selected.isEmpty()) "Nada seleccionado" else "Eliminar ${selected.size} del dispositivo",
                Modifier.fillMaxWidth(), icon = Md.Delete,
            ) {
                val toDelete = groups.flatten().filter { it.id in selected }
                if (toDelete.isNotEmpty()) actions.deleteSongs(toDelete)
            }
        }
    }
}
