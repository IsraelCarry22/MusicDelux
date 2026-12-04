package com.musicdelux.player.ui.settings

import com.musicdelux.player.ui.theme.Md
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.Routes
import com.musicdelux.player.ui.components.ConfirmDialog
import com.musicdelux.player.ui.components.LocalActions
import com.musicdelux.player.ui.components.SimpleTopBar
import com.musicdelux.player.ui.player.SleepTimerSheet
import com.musicdelux.player.ui.songsLabel
import com.musicdelux.player.ui.theme.Palette
import com.musicdelux.player.ui.theme.AccentOptions
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.musicdelux.player.data.Updater
import com.musicdelux.player.data.CoverFixer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen() {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val songs by c.repository.songs.collectAsStateWithLifecycle()
    val scanning by c.repository.isScanning.collectAsStateWithLifecycle()
    val minDur by c.prefs.minDurationSec.collectAsStateWithLifecycle()
    val hidden by c.prefs.hiddenFolders.collectAsStateWithLifecycle()
    val vinyl by c.prefs.vinylMode.collectAsStateWithLifecycle()
    val crossfade by c.prefs.crossfadeSec.collectAsStateWithLifecycle()
    var durDialog by remember { mutableStateOf(false) }
    var hiddenDialog by remember { mutableStateOf(false) }
    var clearDialog by remember { mutableStateOf(false) }
    var timerSheet by remember { mutableStateOf(false) }
    val normalize by c.prefs.normalizeVolume.collectAsStateWithLifecycle()
    val analyzed by c.loudness.lufs.collectAsStateWithLifecycle()
    val analyzing by c.loudness.progress.collectAsStateWithLifecycle()
    val gapless by c.prefs.gaplessAlbums.collectAsStateWithLifecycle()
    val skipSilence by c.prefs.skipSilence.collectAsStateWithLifecycle()
    val accent by c.prefs.accent.collectAsStateWithLifecycle()
    val themeKey by c.prefs.theme.collectAsStateWithLifecycle()
    val widgetCover by c.prefs.widgetCover.collectAsStateWithLifecycle()
    val byId by c.repository.songsById.collectAsStateWithLifecycle()
    val edited = byId.values.filter { it.editVersion > 0 }
    val scope = rememberCoroutineScope()
    val switchColors = SwitchDefaults.colors(checkedTrackColor = Palette.Accent)
    val context = LocalContext.current
    val update by c.updater.state.collectAsStateWithLifecycle()
    val autoUpdate by c.prefs.autoUpdateCheck.collectAsStateWithLifecycle()
    var updateDialog by remember { mutableStateOf<Updater.Release?>(null) }
    val coversState by c.covers.state.collectAsStateWithLifecycle()
    val onlineCovers by c.prefs.onlineCovers.collectAsStateWithLifecycle()
    val coversWifi by c.prefs.coversWifiOnly.collectAsStateWithLifecycle()
    val online by c.network.online.collectAsStateWithLifecycle()
    var installWhenReady by remember { mutableStateOf(false) }
    fun install(file: java.io.File) {
        if (!c.updater.canInstall()) {
            actions.feedback("Permite \"Instalar apps desconocidas\" para Music Delux y vuelve a tocar Instalar", Md.Settings)
            context.startActivity(c.updater.openInstallPermissionSettings())
        } else context.startActivity(c.updater.installIntent(file))
    }
    LaunchedEffect(update) {
        val u = update
        if (u is Updater.State.ReadyToInstall && installWhenReady) { installWhenReady = false; install(u.file) }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            runCatching { c.backup.export(uri) }
                .onSuccess { actions.feedback("Respaldo creado: ${it.playlists} listas, ${it.favorites} favoritos", Md.FileOpen) }
                .onFailure { actions.feedback("No se pudo crear el respaldo", Md.Error) }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { c.backup.import(uri) }
                .onSuccess {
                    c.effects.reloadFromPrefs()
                    actions.feedback("Restaurado: ${it.playlists} listas, ${it.favorites} favoritos, ${it.songsWithData} canciones", Md.Refresh)
                }
                .onFailure { actions.feedback(it.message ?: "No se pudo restaurar", Md.Error) }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        SimpleTopBar("Ajustes", onBack = actions.back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            // Aviso: portadas que se pueden mejorar (solo se descarga si el usuario lo pide).
            (coversState as? CoverFixer.State.Notice)?.let { n ->
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(16.dp)).background(Palette.Accent.copy(alpha = 0.14f)).padding(16.dp)
                ) {
                    Text("Podemos mejorar ${n.count} portadas", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Hay álbumes sin portada o con portada de baja calidad. Podemos buscar versiones en alta calidad " +
                            "(iTunes y Deezer) ahora o más tarde." + if (!online) " Ahora no tienes conexión." else "",
                        style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary,
                    )
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { c.covers.snooze() }) { Text("Después", color = Palette.TextSecondary) }
                        TextButton(onClick = c.covers::fixAll, enabled = online) { Text("Buscar ahora", color = Palette.Accent) }
                    }
                }
            }
            Header("Actualizaciones")
            val u = update
            val available = u is Updater.State.Available
            Item(
                if (available) Md.Forward else Md.Refresh,
                when (u) {
                    is Updater.State.Available -> "¡Nueva versión ${u.release.version} disponible!"
                    is Updater.State.Downloading -> "Descargando ${u.release.version}… ${(u.progress * 100).toInt()} %"
                    is Updater.State.ReadyToInstall -> "Versión ${u.release.version} lista para instalar"
                    Updater.State.Checking -> "Buscando actualizaciones…"
                    else -> "Buscar actualizaciones"
                },
                when (u) {
                    is Updater.State.Available -> "Toca para ver las novedades e instalar"
                    is Updater.State.ReadyToInstall -> "Toca para instalar"
                    Updater.State.UpToDate -> "Tienes la versión más reciente (${c.updater.currentVersion})"
                    is Updater.State.Error -> u.message
                    else -> "Versión instalada: ${c.updater.currentVersion}"
                },
            ) {
                when (u) {
                    is Updater.State.Available -> updateDialog = u.release
                    is Updater.State.ReadyToInstall -> install(u.file)
                    is Updater.State.Downloading, Updater.State.Checking -> Unit
                    else -> scope.launch { c.updater.check() }
                }
            }
            if (u is Updater.State.Downloading) {
                LinearProgressIndicator(progress = { u.progress }, color = Palette.Accent,
                    modifier = Modifier.fillMaxWidth().padding(start = 62.dp, end = 20.dp))
            }
            Item(Md.NotificationsNone, "Buscar automáticamente", "Revisa GitHub al abrir la app (máx. 2 veces al día)",
                trailing = { Switch(autoUpdate, c.prefs::setAutoUpdate, colors = switchColors) }) { c.prefs.setAutoUpdate(!autoUpdate) }

            Header("En línea")
            Item(Md.Image, "Portadas en línea", "Busca portadas en alta calidad en iTunes y Deezer solo cuando lo pidas",
                trailing = { Switch(onlineCovers, c.prefs::setOnlineCovers, colors = switchColors) }) { c.prefs.setOnlineCovers(!onlineCovers) }
            if (onlineCovers) {
                val cs = coversState
                Item(
                    Md.Refresh,
                    when (cs) {
                        is CoverFixer.State.Running -> "Buscando portadas… ${cs.done}/${cs.total}"
                        is CoverFixer.State.Finished -> if (cs.message != null) "Arreglar portadas de todo" else "Listo: ${cs.fixed} portadas mejoradas"
                        else -> "Arreglar portadas de todo"
                    },
                    when (cs) {
                        is CoverFixer.State.Running -> "${cs.fixed} mejoradas hasta ahora · toca para detener"
                        is CoverFixer.State.Finished -> cs.message ?: if (cs.notFound > 0) "${cs.notFound} sin resultados (puedes elegirlas a mano)" else "Todo en orden"
                        is CoverFixer.State.Notice -> "${cs.count} álbumes sin portada o en baja calidad"
                        else -> if (online) "Busca en segundo plano las que faltan o se ven borrosas" else "Sin conexión: se hará cuando tengas Internet"
                    },
                ) {
                    if (cs is CoverFixer.State.Running) c.covers.cancel() else c.covers.fixAll()
                }
                if (cs is CoverFixer.State.Running && cs.total > 0) {
                    LinearProgressIndicator(progress = { cs.done / cs.total.toFloat() }, color = Palette.Accent,
                        modifier = Modifier.fillMaxWidth().padding(start = 62.dp, end = 20.dp))
                }
                Item(Md.WifiOff, "Solo con Wi‑Fi", "\"Arreglar portadas de todo\" no gasta tus datos móviles",
                    trailing = { Switch(coversWifi, c.prefs::setCoversWifiOnly, colors = switchColors) }) { c.prefs.setCoversWifiOnly(!coversWifi) }
            }

            Header("Biblioteca")
            Item(Md.Refresh, "Volver a escanear", if (scanning) "Escaneando…" else "${songsLabel(songs.size)} en la biblioteca") { c.repository.rescan() }
            Item(Md.Timer, "Ignorar audios cortos", if (minDur == 0) "Mostrar todos" else "Ocultar audios de menos de $minDur s") { durDialog = true }
            Item(Md.Folder, "Carpetas ocultas", if (hidden.isEmpty()) "Ninguna" else "${hidden.size} ocultas") { hiddenDialog = true }

            Header("Reproductor")
            Item(Md.Album, "Estilo vinilo", "Muestra la portada como un disco girando", trailing = {
                Switch(vinyl, c.prefs::setVinyl, colors = SwitchDefaults.colors(checkedTrackColor = Palette.Accent))
            }) { c.prefs.setVinyl(!vinyl) }
            Item(Md.Shuffle, "Fundido entre canciones",
                if (crossfade == 0) "Desactivado" else "$crossfade s: la canción se desvanece mientras entra la siguiente") {}
            Slider(
                value = crossfade.toFloat(), onValueChange = { c.prefs.setCrossfade(it.toInt()) },
                valueRange = 0f..12f, steps = 11,
                colors = SliderDefaults.colors(thumbColor = Palette.Accent, activeTrackColor = Palette.Accent),
                modifier = Modifier.padding(start = 62.dp, end = 20.dp),
            )
            Item(Md.GraphicEq, "Normalizar volumen",
                when {
                    analyzing != null -> "Analizando ${analyzing!!.first}/${analyzing!!.second}…"
                    normalize -> "Activo · ${analyzed.size} de ${songs.size} canciones medidas"
                    else -> "Iguala el volumen entre canciones (sin Internet)"
                },
                trailing = { Switch(normalize, c.prefs::setNormalize, colors = switchColors) }) { c.prefs.setNormalize(!normalize) }
            analyzing?.let { (done, total) ->
                LinearProgressIndicator(
                    progress = { if (total == 0) 0f else done / total.toFloat() }, color = Palette.Accent,
                    modifier = Modifier.fillMaxWidth().padding(start = 62.dp, end = 20.dp),
                )
            }
            if (normalize && analyzed.size < songs.size) {
                Row(Modifier.padding(start = 50.dp)) {
                    if (analyzing == null) TextButton(onClick = c.loudness::analyzeLibrary) { Text("Medir toda la biblioteca ahora", color = Palette.Accent) }
                    else TextButton(onClick = c.loudness::cancelLibrary) { Text("Detener", color = Palette.TextSecondary) }
                }
            }
            Item(Md.Album, "Sin fundido en discos continuos", "Pistas seguidas del mismo álbum suenan sin pausas ni fundido",
                trailing = { Switch(gapless, c.prefs::setGaplessAlbums, colors = switchColors) }) { c.prefs.setGaplessAlbums(!gapless) }
            Item(Md.Speed, "Saltar silencios", "Recorta los silencios largos al inicio, final o entre pistas",
                trailing = { Switch(skipSilence, c.prefs::setSkipSilence, colors = switchColors) }) { c.prefs.setSkipSilence(!skipSilence) }
            Item(Md.Tune, "Ecualizador y efectos", "Bandas, graves, virtualizador, reverberación") { actions.navigate(Routes.EQUALIZER) }
            Item(Md.Bedtime, "Temporizador de apagado", "Detén la música automáticamente") { timerSheet = true }

            Header("Apariencia")
            Text("Tema", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 20.dp, top = 6.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(com.musicdelux.player.ui.theme.AppThemes.list) { t ->
                    ThemeSwatch(t, themeKey == t.key) { c.prefs.setTheme(t.key) }
                }
            }
            Text(
                "Cambia el fondo de toda la app; en los temas claros los textos se vuelven oscuros solos.",
                style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp),
            )
            Text("Color de acento", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 20.dp, top = 6.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    ColorDot(Brush.sweepGradient(AccentOptions.list.map { it.second } + AccentOptions.list.first().second), accent == "auto", "Auto") { c.prefs.setAccent("auto") }
                }
                items(AccentOptions.list) { (key, color) ->
                    ColorDot(Brush.linearGradient(listOf(color, color)), accent == key, null) { c.prefs.setAccent(key) }
                }
            }
            Text(
                if (accent == "auto") "Automático: el color cambia según la portada de lo que suena." else "Toca \"Auto\" para usar el color de cada portada.",
                style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp),
            )
            Item(Md.Image, "Portada de fondo en los widgets", if (widgetCover) "Portada difuminada" else "Fondo transparente",
                trailing = { Switch(widgetCover, c.prefs::setWidgetCover, colors = switchColors) }) { c.prefs.setWidgetCover(!widgetCover) }

            Header("Herramientas")
            Item(Md.TrendingUp, "Tu año en música", "Tu resumen anual con tarjetas para compartir") { actions.navigate(Routes.WRAPPED) }
            Item(Md.Album, "Buscar duplicados", "Encuentra canciones repetidas y libera espacio") { actions.navigate(Routes.DUPLICATES) }
            Item(Md.LocalOffer, "Guardar ediciones en los archivos",
                if (edited.isEmpty()) "No hay canciones con etiquetas editadas" else "${edited.size} canciones editadas en la app") {
                if (edited.isNotEmpty()) actions.writeTags(edited)
            }

            Header("Respaldo")
            Item(Md.FileOpen, "Crear respaldo", "Listas, favoritos, estadísticas, letras, portadas y ajustes en un .zip") {
                exportLauncher.launch("MusicDelux-respaldo-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".zip")
            }
            Item(Md.Refresh, "Restaurar respaldo", "Combina un respaldo con lo que ya tienes (no borra nada)") {
                importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
            }

            Header("Privacidad")
            Item(Md.DeleteSweep, "Borrar historial", "Reinicia recientes y más reproducidos") { clearDialog = true }
            Item(Md.WifiOff, "Tu música no sale del teléfono",
                "Internet solo se usa para actualizaciones y, si lo pides, para buscar portadas o abrir el navegador. " +
                    "Solo se envían el artista y el álbum. Sin conexión, nada de esto se intenta.") {}

            Header("Acerca de")
            Item(Md.Info, "Music Delux", "Versión ${com.musicdelux.player.BuildConfig.VERSION_NAME}") {}
        }
    }

    if (durDialog) {
        val options = listOf(0, 10, 30, 60)
        AlertDialog(
            onDismissRequest = { durDialog = false }, containerColor = Palette.Surface,
            title = { Text("Ignorar audios más cortos de…") },
            text = {
                Column {
                    options.forEach { o ->
                        Row(
                            Modifier.fillMaxWidth().clickable { c.prefs.setMinDuration(o); c.repository.rescan(); durDialog = false },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(minDur == o, null, colors = RadioButtonDefaults.colors(selectedColor = Palette.Accent))
                            Text(if (o == 0) "No ignorar" else "$o segundos")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { durDialog = false }) { Text("Cerrar") } },
        )
    }
    if (hiddenDialog) {
        AlertDialog(
            onDismissRequest = { hiddenDialog = false }, containerColor = Palette.Surface,
            title = { Text("Carpetas ocultas") },
            text = {
                Column {
                    if (hidden.isEmpty()) Text("No hay carpetas ocultas. Oculta una desde la pestaña Carpetas.")
                    hidden.sorted().forEach { path ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(path, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                            IconButton(onClick = { c.prefs.setFolderHidden(path, false) }) { Icon(Md.Visibility, "Mostrar") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { hiddenDialog = false }) { Text("Cerrar") } },
        )
    }
    if (clearDialog) ConfirmDialog("Borrar historial", "Se reiniciarán las listas de recientes y más reproducidos.", "Borrar",
        onDismiss = { clearDialog = false }) { c.repository.clearHistory() }
    if (timerSheet) SleepTimerSheet { timerSheet = false }
    updateDialog?.let { r ->
        AlertDialog(
            onDismissRequest = { updateDialog = null }, containerColor = Palette.Surface,
            title = { Text("Music Delux ${r.version}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Tienes la ${c.updater.currentVersion}. Novedades:", color = Palette.TextSecondary, fontSize = 13.sp)
                    Spacer(Modifier.size(8.dp))
                    Text(cleanNotes(r.notes).ifBlank { "Mejoras y correcciones." })
                    if (r.size > 0) Text("\nTamaño: %.1f MB".format(r.size / 1_048_576.0), color = Palette.TextSecondary, fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    updateDialog = null; installWhenReady = true; c.updater.download(r)
                }) { Text("Instalar", color = Palette.Accent) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { c.updater.skip(r); updateDialog = null }) { Text("Omitir versión", color = Palette.TextSecondary) }
                    TextButton(onClick = { updateDialog = null }) { Text("Ahora no") }
                }
            },
        )
    }
}

@Composable
private fun Header(text: String) {
    Text(text, color = Palette.Accent, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 6.dp))
}

@Composable
private fun Item(icon: ImageVector, title: String, subtitle: String, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Palette.TextSecondary)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium)
        }
        trailing?.invoke()
    }
}

/** Muestra de un tema: su fondo, una franja de superficie, el acento y "Aa" con su color de texto. */
@Composable
private fun ThemeSwatch(t: com.musicdelux.player.ui.theme.AppTheme, selected: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            Modifier.size(width = 58.dp, height = 76.dp).clip(RoundedCornerShape(14.dp)).background(t.background)
                .border(if (selected) 3.dp else 1.dp, if (selected) Palette.Accent else Palette.TextPrimary.copy(alpha = 0.15f), RoundedCornerShape(14.dp)),
        ) {
            Text("Aa", Modifier.align(Alignment.TopStart).padding(8.dp), color = t.text, fontSize = 15.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(24.dp).background(t.surfaceHigh)) {
                Box(Modifier.align(Alignment.CenterStart).padding(start = 8.dp).size(10.dp).clip(CircleShape).background(Palette.Accent))
                Box(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).size(width = 22.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(t.textSecondary))
            }
        }
        Text(t.name, fontSize = 11.sp, color = if (selected) Palette.Accent else Palette.TextSecondary, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun ColorDot(brush: Brush, selected: Boolean, label: String?, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(brush)
            .border(if (selected) 3.dp else 0.dp, Palette.TextPrimary, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (label != null) Text(label, fontSize = 11.sp, color = Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
    }
}

/** Quita el formato Markdown de las notas de la versión para mostrarlas como texto. */
private fun cleanNotes(md: String): String = md.lines()
    .filterNot { it.trim().startsWith("<!--") }
    .joinToString("\n") { line ->
        line.replace(Regex("""^#{1,6}\s*"""), "").replace("**", "").replace(Regex("""^\s*[-*]\s+"""), "• ").replace("`", "")
    }.trim()
