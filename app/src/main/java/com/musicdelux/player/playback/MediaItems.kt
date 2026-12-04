package com.musicdelux.player.playback

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.musicdelux.player.data.Song

const val EXTRA_SONG_ID = "song_id"

fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id.toString())
    .setUri(uri)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(displayArtist)
            .setAlbumTitle(displayAlbum)
            // La versión va en la dirección: si cambias la portada, la notificación la vuelve a cargar.
            .setArtworkUri(artworkUri.buildUpon().fragment("v$editVersion").build())
            // Duración conocida desde el inicio: la barra de la notificación no se encoge al cambiar de canción.
            .apply { if (duration > 0) setDurationMs(duration) }
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .setExtras(android.os.Bundle().apply { putLong(EXTRA_SONG_ID, id) })
            .build()
    )
    .build()
