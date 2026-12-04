package com.musicdelux.player.playback

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.musicdelux.player.data.MusicRepository
import com.musicdelux.player.data.Song

/**
 * Árbol de navegación para Android Auto (y otros controladores que exploran la biblioteca).
 * Las canciones llevan el id "ctx|<carpeta>|<canción>" para reproducir toda la lista
 * desde la canción elegida.
 */
class LibraryTree(private val repo: MusicRepository) {

    companion object {
        const val ROOT = "root"
        private const val SEP = "|"
    }

    private fun folder(id: String, title: String, subtitle: String? = null, art: Uri? = null, playable: Boolean = false) =
        MediaItem.Builder().setMediaId(id).setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title).setSubtitle(subtitle).setArtworkUri(art)
                .setIsBrowsable(true).setIsPlayable(playable)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build()
        ).build()

    fun root(): MediaItem = folder(ROOT, "Music Delux")

    fun item(id: String): MediaItem? = when {
        id == ROOT -> root()
        id.startsWith("ctx$SEP") -> id.split(SEP).getOrNull(2)?.toLongOrNull()?.let(repo::song)?.toMediaItem()
        else -> id.toLongOrNull()?.let(repo::song)?.toMediaItem()
    }

    fun children(parent: String): List<MediaItem> = when (parent) {
        ROOT -> listOf(
            folder("fav", "Mis favoritos"),
            folder("mixes", "Tus mixes"),
            folder("playlists", "Listas"),
            folder("recent", "Recientes"),
            folder("most", "Más escuchadas"),
            folder("added", "Recién agregadas"),
            folder("albums", "Álbumes"),
            folder("artists", "Artistas"),
        )
        "playlists" -> repo.playlists.value.map { folder("pl:${it.id}", it.name, "${it.songs.size} canciones", it.songs.firstOrNull()?.artworkUri) } +
            repo.rulePlaylists.value.map { folder("rp:${it.id}", it.name, "Lista inteligente · ${it.songs.size}", it.songs.firstOrNull()?.artworkUri) }
        "albums" -> repo.albums.value.take(500).map { folder("al:${it.id}", it.title, it.artist, it.cover.artworkUri) }
        "artists" -> repo.artists.value.take(500).map { folder("ar:${it.name}", it.name, "${it.songs.size} canciones", it.cover.artworkUri) }
        "mixes" -> repo.homeFeed.value.mixes.mapIndexed { i, m -> folder("mix:$i", m.title, m.subtitle, m.cover.artworkUri) }
        else -> songsOf(parent).take(500).map { s ->
            s.toMediaItem().buildUpon().setMediaId(listOf("ctx", parent, s.id.toString()).joinToString(SEP)).build()
        }
    }

    fun songsOf(parent: String): List<Song> = when {
        parent == "fav" -> repo.favorites.value
        parent == "recent" -> repo.recentlyPlayed.value
        parent == "most" -> repo.mostPlayed.value
        parent == "added" -> repo.recentlyAdded.value
        parent.startsWith("pl:") -> repo.playlists.value.firstOrNull { it.id.toString() == parent.drop(3) }?.songs.orEmpty()
        parent.startsWith("rp:") -> repo.rulePlaylists.value.firstOrNull { it.id.toString() == parent.drop(3) }?.songs.orEmpty()
        parent.startsWith("al:") -> repo.albums.value.firstOrNull { it.id.toString() == parent.drop(3) }?.songs.orEmpty()
        parent.startsWith("ar:") -> repo.artists.value.firstOrNull { it.name == parent.drop(3) }?.songs.orEmpty()
        parent.startsWith("mix:") -> repo.homeFeed.value.mixes.getOrNull(parent.drop(4).toIntOrNull() ?: -1)?.songs.orEmpty()
        else -> emptyList()
    }

    /** Si el id viene de una lista ("ctx|…"), devuelve la lista completa y la posición inicial. */
    fun expand(mediaId: String): Pair<List<Song>, Int>? {
        val parts = mediaId.split(SEP)
        if (parts.size != 3 || parts[0] != "ctx") return null
        val songs = songsOf(parts[1])
        val idx = songs.indexOfFirst { it.id.toString() == parts[2] }
        return if (idx < 0) null else songs to idx
    }
}
