package com.musicdelux.player.ui

import com.musicdelux.player.ui.theme.Md
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.musicdelux.player.AppContainer
import com.musicdelux.player.data.Song
import com.musicdelux.player.ui.components.AddToPlaylistDialog
import com.musicdelux.player.ui.components.AppActions
import com.musicdelux.player.ui.components.CollectionMenuSheet
import com.musicdelux.player.ui.components.ConfirmDialog
import com.musicdelux.player.ui.components.EditTagsSheet
import com.musicdelux.player.ui.components.SongDetailsSheet
import com.musicdelux.player.ui.player.SleepTimerSheet
import com.musicdelux.player.ui.player.SpeedSheet
import android.app.Activity
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import com.musicdelux.player.ui.components.FeedbackHost
import com.musicdelux.player.ui.components.FeedbackState
import com.musicdelux.player.ui.components.LocalActions
import com.musicdelux.player.ui.components.MenuAction
import com.musicdelux.player.ui.components.SongMenuSheet
import com.musicdelux.player.ui.detail.DetailScreen
import com.musicdelux.player.ui.equalizer.EqualizerScreen
import com.musicdelux.player.ui.home.HomeScreen
import com.musicdelux.player.ui.player.MiniPlayer
import com.musicdelux.player.ui.player.NowPlayingScreen
import com.musicdelux.player.ui.search.SearchScreen
import com.musicdelux.player.ui.settings.SettingsScreen
import com.musicdelux.player.data.TagWriter
import com.musicdelux.player.ui.components.RulePlaylistEditor
import com.musicdelux.player.ui.player.KaraokeScreen
import com.musicdelux.player.ui.stats.DuplicatesScreen
import com.musicdelux.player.ui.stats.WrappedScreen
import com.musicdelux.player.ui.theme.Palette

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("Sin contenedor") }

object Routes {
    const val HOME = "home"
    const val EQUALIZER = "equalizer"
    const val SEARCH = "search"
    const val SETTINGS = "settings"
    fun album(id: Long) = "detail/album/$id"
    fun artist(name: String) = "detail/artist/${Uri.encode(name)}"
    fun genre(name: String) = "detail/genre/${Uri.encode(name)}"
    fun folder(path: String) = "detail/folder/${Uri.encode(path)}"
    fun playlist(id: Long) = "detail/playlist/$id"
    fun smart(key: String) = "detail/smart/$key"
    fun mix(index: Int) = "detail/mix/$index"
    fun rules(id: Long) = "detail/rules/$id"
    const val WRAPPED = "wrapped"
    const val DUPLICATES = "duplicates"
}

private data class CollectionMenu(val title: String, val songs: List<Song>, val extra: List<MenuAction>)

@Composable
fun MusicDeluxApp(container: AppContainer) {
    val nav = rememberNavController()
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    var songMenu by remember { mutableStateOf<Pair<Song, Long?>?>(null) }
    var collectionMenu by remember { mutableStateOf<CollectionMenu?>(null) }
    var addToPlaylist by remember { mutableStateOf<List<Song>?>(null) }
    val feedback = remember { FeedbackState() }
    var details by remember { mutableStateOf<Song?>(null) }
    var editing by remember { mutableStateOf<Song?>(null) }
    var tool by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf<List<Song>?>(null) }
    var pendingDelete by remember { mutableStateOf<List<Song>>(emptyList()) }
    var coverFor by remember { mutableStateOf<List<Song>>(emptyList()) }
    var coverPicker by remember { mutableStateOf<Song?>(null) }
    var artistPicker by remember { mutableStateOf<Pair<String, Song?>?>(null) }
    var artistForGallery by remember { mutableStateOf<String?>(null) }
    var webRequest by remember { mutableStateOf<com.musicdelux.player.ui.web.WebRequest?>(null) }
    /** Editor de lista inteligente: null = cerrado, -1 = nueva, id = editar. */
    var rulesEditor by remember { mutableStateOf<Long?>(null) }
    var karaoke by rememberSaveable { mutableStateOf(false) }
    var pendingWrite by remember { mutableStateOf<List<Song>>(emptyList()) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun onDeleted(songs: List<Song>) {
        container.player.removeSongs(songs.map { it.id }.toSet())
        container.repository.rescan()
        feedback.show(if (songs.size == 1) "Eliminada del dispositivo" else "${songs.size} canciones eliminadas", Md.Delete)
    }

    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val songs = pendingDelete
        if (res.resultCode != Activity.RESULT_OK || songs.isEmpty()) return@rememberLauncherForActivityResult
        if (Build.VERSION.SDK_INT >= 30) onDeleted(songs)
        else if (SongFiles.deleteLegacy(context, songs, deleteLauncher = null)) onDeleted(songs)
    }
    val coverLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val songs = coverFor.takeIf { it.isNotEmpty() } ?: return@rememberLauncherForActivityResult
        coverFor = emptyList()
        if (uri != null) scope.launch {
            val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.musicdelux.player.data.CoverStore.save(context, songs.first().id, uri)
            }
            if (file != null) container.repository.setCoverFile(songs.map { it.id }, file)
            feedback.show(
                when { file == null -> "No se pudo usar esa imagen"; songs.size > 1 -> "Portada aplicada a ${songs.size} canciones"; else -> "Portada actualizada" },
                Md.Image,
            )
        }
    }

    val artistLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val name = artistForGallery ?: return@rememberLauncherForActivityResult
        artistForGallery = null
        if (uri != null) scope.launch {
            val ok = container.artistImages.setFromUri(name, uri)
            feedback.show(if (ok) "Imagen de $name actualizada" else "No se pudo usar esa imagen", Md.Person)
        }
    }

    // ---- Guardar etiquetas dentro de los archivos ----
    lateinit var writeLauncherRef: (IntentSenderRequest) -> Unit
    suspend fun doWrite(songs: List<Song>) {
        var ok = 0; var unsupported = 0; var failed = 0
        for ((i, s) in songs.withIndex()) {
            when (val r = TagWriter.write(context, s)) {
                TagWriter.Result.Ok -> ok++
                TagWriter.Result.Unsupported -> unsupported++
                is TagWriter.Result.Failed -> failed++
                is TagWriter.Result.NeedsPermission -> { // Android 10: un permiso por archivo
                    pendingWrite = songs.drop(i)
                    writeLauncherRef(IntentSenderRequest.Builder(r.error.userAction.actionIntent.intentSender).build())
                    return
                }
            }
        }
        val msg = when {
            failed == 0 && unsupported == 0 -> if (ok == 1) "Etiquetas guardadas en el archivo" else "$ok archivos actualizados"
            ok == 0 && unsupported > 0 && failed == 0 -> "Este formato no permite guardar etiquetas"
            else -> "$ok guardadas · ${failed + unsupported} no se pudieron"
        }
        feedback.show(msg, if (failed == 0) Md.LocalOffer else Md.Error)
    }
    val writeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val songs = pendingWrite
        pendingWrite = emptyList()
        if (res.resultCode == Activity.RESULT_OK && songs.isNotEmpty()) scope.launch { doWrite(songs) }
    }
    writeLauncherRef = { writeLauncher.launch(it) }

    fun requestWrite(songs: List<Song>) {
        val list = songs.filter(TagWriter::isSupported)
        if (list.isEmpty()) { feedback.show("Este formato no permite guardar etiquetas", Md.Error); return }
        if (Build.VERSION.SDK_INT >= 30) {
            pendingWrite = list
            val pi = MediaStore.createWriteRequest(context.contentResolver, list.map { it.uri })
            writeLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
        } else scope.launch { doWrite(list) }
    }

    fun requestDelete(songs: List<Song>) {
        pendingDelete = songs
        if (Build.VERSION.SDK_INT >= 30) {
            val pi = MediaStore.createDeleteRequest(context.contentResolver, songs.map { it.uri })
            deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
        } else confirmDelete = songs // en Android 10 o menor confirmamos nosotros
    }

    val actions = remember(nav) {
        AppActions(
            navigate = { route -> playerOpen = false; nav.navigate(route) { launchSingleTop = true } },
            back = { nav.popBackStack() },
            openPlayer = { playerOpen = true },
            showSongMenu = { s, pid -> songMenu = s to pid },
            showCollectionMenu = { t, s, e -> collectionMenu = CollectionMenu(t, s, e) },
            addToPlaylist = { addToPlaylist = it },
            feedback = { text, icon -> feedback.show(text, icon) },
            showDetails = { details = it },
            editTags = { editing = it },
            pickCover = { song -> coverPicker = song },
            setRingtone = { song ->
                when (SongFiles.setRingtone(context, song)) {
                    SongFiles.RingtoneResult.OK -> feedback.show("Establecida como tono de llamada", Md.NotificationsActive)
                    SongFiles.RingtoneResult.NEEDS_PERMISSION -> feedback.show("Permite \"Modificar ajustes\" y vuelve a intentarlo", Md.Settings)
                    SongFiles.RingtoneResult.FAILED -> feedback.show("No se pudo establecer el tono", Md.Error)
                }
            },
            deleteSongs = { requestDelete(it) },
            openSpeed = { tool = "speed" },
            openTimer = { tool = "timer" },
            editRules = { rulesEditor = it ?: -1L },
            writeTags = { requestWrite(it) },
            openKaraoke = { karaoke = true },
            openWeb = { webRequest = it },
            pickArtistImage = { name, fallback -> artistPicker = name to fallback },
        )
    }

    // Al abrir la app: ¿hay versión nueva en GitHub? (como mucho cada 12 h, se puede desactivar)
    androidx.compose.runtime.LaunchedEffect(Unit) {
        container.updater.autoCheck()?.let {
            feedback.show("Nueva versión ${it.version} disponible · ve a Ajustes", Md.Refresh)
        }
    }

    // Portadas: revisión local en segundo plano (sin red) y aviso si hay portadas mejorables.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        container.covers.scheduleDetection()
        container.covers.state.collect { st ->
            if (st is com.musicdelux.player.data.CoverFixer.State.Notice) {
                feedback.show("Podemos mejorar ${st.count} portadas · ve a Ajustes", Md.Image)
            }
        }
    }

    // Letra de la canción que suena: si no tiene, se busca en LRCLIB en segundo plano (solo con red).
    androidx.compose.runtime.LaunchedEffect(Unit) {
        container.player.currentSong.collect { s -> if (s != null) container.lyrics.prefetch(s) }
    }

    // Al reproducir una canción desde la app se abre la pantalla del reproductor.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        container.player.openRequests.collect { karaoke = false; playerOpen = true }
    }

    CompositionLocalProvider(LocalContainer provides container, LocalActions provides actions) {
        val current by container.player.currentSong.collectAsStateWithLifecycle()
        BackHandler(enabled = playerOpen) { playerOpen = false }

        Box(Modifier.fillMaxSize().background(Palette.Background)) {
            Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                NavHost(
                    navController = nav, startDestination = Routes.HOME, modifier = Modifier.weight(1f),
                    enterTransition = { fadeIn(tween(180)) }, exitTransition = { fadeOut(tween(180)) },
                ) {
                    composable(Routes.HOME) { HomeScreen() }
                    composable(Routes.EQUALIZER) { EqualizerScreen() }
                    composable(Routes.SEARCH) { SearchScreen() }
                    composable(Routes.SETTINGS) { SettingsScreen() }
                    composable(Routes.WRAPPED) { WrappedScreen() }
                    composable(Routes.DUPLICATES) { DuplicatesScreen() }
                    composable(
                        "detail/{type}/{key}",
                        arguments = listOf(
                            navArgument("type") { type = NavType.StringType },
                            navArgument("key") { type = NavType.StringType },
                        ),
                    ) { entry ->
                        DetailScreen(
                            type = entry.arguments?.getString("type").orEmpty(),
                            key = Uri.decode(entry.arguments?.getString("key").orEmpty()),
                        )
                    }
                }
                if (current != null) MiniPlayer(onOpen = { playerOpen = true })
            }

            AnimatedVisibility(
                visible = playerOpen && current != null,
                enter = slideInVertically(tween(320)) { it } + fadeIn(),
                exit = slideOutVertically(tween(280)) { it } + fadeOut(),
            ) {
                NowPlayingScreen(onClose = { playerOpen = false })
            }

            AnimatedVisibility(visible = karaoke && current != null, enter = fadeIn(), exit = fadeOut()) {
                KaraokeScreen(onClose = { karaoke = false })
            }

            AnimatedVisibility(visible = webRequest != null, enter = fadeIn(), exit = fadeOut()) {
                // Se recuerda la última petición para que la animación de salida tenga contenido.
                val last = remember { mutableStateOf(webRequest) }
                webRequest?.let { last.value = it }
                last.value?.let { com.musicdelux.player.ui.web.WebScreen(it, onClose = { webRequest = null }) }
            }

            FeedbackHost(
                feedback,
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (playerOpen || current == null) 24.dp else 84.dp),
            )
        }

        songMenu?.let { (s, pid) -> SongMenuSheet(s, pid) { songMenu = null } }
        collectionMenu?.let { m -> CollectionMenuSheet(m.title, m.songs, m.extra) { collectionMenu = null } }
        addToPlaylist?.let { s -> AddToPlaylistDialog(s) { addToPlaylist = null } }
        details?.let { s -> SongDetailsSheet(s, onEdit = { details = null; editing = s }) { details = null } }
        editing?.let { s -> EditTagsSheet(s) { editing = null } }
        artistPicker?.let { (name, fallback) ->
            com.musicdelux.player.ui.components.ArtistPickerSheet(
                name, fallback,
                onGallery = {
                    artistPicker = null
                    artistForGallery = name
                    artistLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onDismiss = { artistPicker = null },
            )
        }
        coverPicker?.let { s ->
            com.musicdelux.player.ui.components.CoverPickerSheet(
                s,
                onGallery = { songs ->
                    coverPicker = null
                    coverFor = songs
                    coverLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onDismiss = { coverPicker = null },
            )
        }
        rulesEditor?.let { id -> RulePlaylistEditor(id.takeIf { it > 0 }) { rulesEditor = null } }
        IncomingHandler()
        when (tool) {
            "speed" -> SpeedSheet { tool = null }
            "timer" -> SleepTimerSheet { tool = null }
        }
        confirmDelete?.let { songs ->
            ConfirmDialog(
                "Eliminar del dispositivo",
                if (songs.size == 1) "¿Borrar \"${songs.first().title}\" del teléfono? No se puede deshacer."
                else "¿Borrar ${songs.size} canciones del teléfono? No se puede deshacer.",
                "Eliminar", onDismiss = { confirmDelete = null },
            ) {
                if (SongFiles.deleteLegacy(context, songs) { sender ->
                        deleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
                    }) onDeleted(songs)
            }
        }
    }
}
