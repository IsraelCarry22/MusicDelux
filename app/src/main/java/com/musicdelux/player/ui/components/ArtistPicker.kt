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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.musicdelux.player.data.ArtistCandidate
import com.musicdelux.player.data.ArtistImages
import com.musicdelux.player.data.Http
import com.musicdelux.player.data.Song
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.theme.Md
import com.musicdelux.player.ui.theme.Palette
import com.musicdelux.player.ui.web.WebRequest
import kotlinx.coroutines.launch

/** Elegir la foto de un artista: resultados de Deezer, galería del teléfono o navegador. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistPickerSheet(name: String, fallback: Song?, onGallery: () -> Unit, onDismiss: () -> Unit) {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val scope = rememberCoroutineScope()
    val online by c.network.online.collectAsStateWithLifecycle()
    val enabled by c.prefs.onlineCovers.collectAsStateWithLifecycle()
    val images by c.artistImages.paths.collectAsStateWithLifecycle()
    val hasCustom = images.containsKey(c.artistImages.key(name))

    var query by remember { mutableStateOf(name) }
    var submitted by remember { mutableStateOf(name) }
    var results by remember { mutableStateOf<List<ArtistCandidate>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var applying by remember { mutableStateOf<ArtistCandidate?>(null) }

    LaunchedEffect(submitted, online, enabled) {
        if (!c.network.coversAllowed()) { results = null; return@LaunchedEffect }
        loading = true
        results = ArtistImages.search(submitted)
        loading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Palette.Surface,
    ) {
        Column(Modifier.fillMaxHeight(0.9f).navigationBarsPadding().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ArtistImage(name, fallback, Modifier.size(56.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Imagen del artista", style = MaterialTheme.typography.titleLarge)
                    Text(name, style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (hasCustom) TextButton(onClick = {
                    c.artistImages.remove(name)
                    actions.feedback("Imagen del artista quitada", Md.Person)
                    onDismiss()
                }) { Text("Quitar", color = Palette.TextSecondary) }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SoftButton("Galería", Modifier.weight(1f), Md.Image) { onGallery() }
                SoftButton("Buscar en la web", Modifier.weight(1f), Md.Language) {
                    onDismiss()
                    actions.openWeb(WebRequest.artist(name))
                }
            }
            OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text("Nombre del artista") },
                trailingIcon = { IconButton(onClick = { submitted = query }) { Icon(Md.Search, "Buscar") } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submitted = query }),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Accent, cursorColor = Palette.Accent),
            )
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxSize()) {
                when {
                    !enabled -> Info("La búsqueda en línea está desactivada en Ajustes. Puedes elegir una imagen de la galería.")
                    !online -> Info("Sin conexión. Elige una imagen de la galería o vuelve a intentarlo con Internet.")
                    loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Palette.Accent)
                    results.isNullOrEmpty() -> Info("No se encontraron fotos. Prueba con otro nombre o busca en la web.")
                    else -> LazyVerticalGrid(GridCells.Fixed(3), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(results.orEmpty()) { cand ->
                            Column(
                                Modifier.clickable(enabled = applying == null) {
                                    applying = cand
                                    scope.launch {
                                        val bytes = Http.bytes(cand.imageUrl) ?: Http.bytes(cand.thumbUrl)
                                        val ok = bytes != null && c.artistImages.setFromBytes(name, bytes) != null
                                        applying = null
                                        actions.feedback(if (ok) "Imagen de $name actualizada" else "No se pudo descargar esa imagen", Md.Person)
                                        if (ok) onDismiss()
                                    }
                                },
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box {
                                    AsyncImage(
                                        cand.thumbUrl, cand.name,
                                        Modifier.fillMaxWidth().aspectRatio(1f).clip(CircleShape).background(Palette.SurfaceHigh),
                                        contentScale = ContentScale.Crop,
                                    )
                                    if (applying == cand) Box(
                                        Modifier.matchParentSize().clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)),
                                        contentAlignment = Alignment.Center,
                                    ) { CircularProgressIndicator(Modifier.size(26.dp), color = Color.White, strokeWidth = 2.dp) }
                                }
                                Text(cand.name, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                                Text("Deezer · 1000 px", fontSize = 10.sp, color = Palette.TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Info(text: String) {
    Text(text, Modifier.fillMaxWidth().padding(24.dp), color = Palette.TextSecondary, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
}
