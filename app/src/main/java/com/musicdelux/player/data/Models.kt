package com.musicdelux.player.data

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val duration: Long,
    val path: String,
    val folderPath: String,
    val folderName: String,
    val dateAdded: Long,
    val size: Long,
    val track: Int,
    val year: Int,
    val genre: String?,
    val mimeType: String?,
    /** ALBUM_ID real de MediaStore (para la portada), aunque se edite el álbum. */
    val mediaAlbumId: Long = albumId,
    /** Portada personalizada elegida por el usuario. */
    val coverPath: String? = null,
    val editVersion: Long = 0,
) {
    val uri: Uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
    val albumArtUri: Uri get() = ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), mediaAlbumId)
    val artwork: Artwork get() = Artwork(id, uri, albumArtUri, coverPath, editVersion)
    /** URI de portada para la notificación / widget. */
    val artworkUri: Uri get() = coverPath?.let { Uri.fromFile(java.io.File(it)) } ?: albumArtUri
    val displayArtist: String get() = displayName(artist, "Artista desconocido")
    val displayAlbum: String get() = displayName(album, "Álbum desconocido")
}

/** Modelo que entiende el cargador de imágenes (Coil) para portadas locales. */
data class Artwork(
    val songId: Long,
    val songUri: Uri,
    val albumArtUri: Uri,
    val coverPath: String? = null,
    val version: Long = 0,
)

/** Aplica las etiquetas editadas por el usuario. */
fun Song.withEdit(e: com.musicdelux.player.data.db.SongEditEntity, albumIdsByName: Map<String, Long>): Song {
    val newAlbum = e.album
    val newAlbumId = if (newAlbum == null) albumId
    else albumIdsByName[newAlbum.lowercase()] ?: -(newAlbum.lowercase().hashCode().toLong() and 0x7fffffffL) - 1
    return copy(
        title = e.title ?: title,
        artist = e.artist ?: artist,
        album = newAlbum ?: album,
        albumId = newAlbumId,
        genre = e.genre ?: genre,
        year = e.year ?: year,
        track = e.track ?: track,
        coverPath = e.coverPath,
        editVersion = e.updatedAt,
    )
}

data class Album(val id: Long, val title: String, val artist: String, val songs: List<Song>) {
    val cover: Song get() = songs.first()
    val year: Int get() = songs.maxOf { it.year }
}

data class Artist(val name: String, val songs: List<Song>, val albumCount: Int) {
    val cover: Song get() = songs.first()
}

data class Genre(val name: String, val songs: List<Song>)

data class Folder(val path: String, val name: String, val songs: List<Song>)

data class Playlist(val id: Long, val name: String, val songs: List<Song>)

/** Listas automáticas. */
enum class SmartList(val key: String, val title: String) {
    FAVORITES("favorites", "Mis favoritos"),
    RECENTLY_ADDED("recent_added", "Últimos agregados"),
    RECENTLY_PLAYED("recent_played", "Reproducciones recientes"),
    MOST_PLAYED("most_played", "Más reproducidos");

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key }
    }
}

fun displayName(raw: String?, fallback: String): String =
    if (raw.isNullOrBlank() || raw == "<unknown>") fallback else raw

/** Mezcla automática generada a partir de tus gustos. */
data class Mix(val title: String, val subtitle: String, val songs: List<Song>) {
    val cover: Song get() = songs.first()
}

data class HomeFeed(
    val recommended: List<Song> = emptyList(),
    val mixes: List<Mix> = emptyList(),
    val rediscover: List<Song> = emptyList(),
    val unplayed: List<Song> = emptyList(),
)

data class MonthStats(val plays: Int = 0, val minutes: Long = 0)
