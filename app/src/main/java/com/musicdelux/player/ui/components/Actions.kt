package com.musicdelux.player.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector
import com.musicdelux.player.data.Song

/** Acción extra para un menú de colección (p. ej. "Ocultar carpeta"). */
data class MenuAction(val label: String, val icon: ImageVector, val onClick: () -> Unit)

class AppActions(
    val navigate: (String) -> Unit,
    val back: () -> Unit,
    val openPlayer: () -> Unit,
    val showSongMenu: (song: Song, playlistId: Long?) -> Unit,
    val showCollectionMenu: (title: String, songs: List<Song>, extra: List<MenuAction>) -> Unit,
    val addToPlaylist: (List<Song>) -> Unit,
    /** Muestra una notificación animada breve ("Añadido a favoritos", etc.). */
    val feedback: (text: String, icon: ImageVector) -> Unit,
    val showDetails: (Song) -> Unit,
    val editTags: (Song) -> Unit,
    val pickCover: (Song) -> Unit,
    val setRingtone: (Song) -> Unit,
    val deleteSongs: (List<Song>) -> Unit,
    val openSpeed: () -> Unit,
    val openTimer: () -> Unit,
    /** Abre el editor de lista inteligente (null = nueva). */
    val editRules: (Long?) -> Unit,
    /** Guarda las etiquetas editadas dentro de los archivos (pide permiso si hace falta). */
    val writeTags: (List<Song>) -> Unit,
    val openKaraoke: () -> Unit,
    /** Navegador dentro de la app para buscar una portada o una letra. */
    val openWeb: (com.musicdelux.player.ui.web.WebRequest) -> Unit,
    /** Elegir la foto de un artista (en línea, galería o navegador). */
    val pickArtistImage: (name: String, fallback: Song?) -> Unit,
)

val LocalActions = staticCompositionLocalOf<AppActions> { error("AppActions no disponible") }
