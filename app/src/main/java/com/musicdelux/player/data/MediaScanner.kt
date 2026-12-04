package com.musicdelux.player.data

import android.content.Context
import android.os.Build
import android.provider.MediaStore
import java.io.File

/** Lee los audios del dispositivo desde MediaStore (sin red). */
object MediaScanner {

    fun scan(context: Context, minDurationSec: Int): List<Song> {
        val resolver = context.contentResolver
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.DATA)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.YEAR)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= 30) add(MediaStore.Audio.Media.GENRE)
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.DURATION} >= ?"
        val args = arrayOf((minDurationSec * 1000L).toString())
        val legacyGenres = if (Build.VERSION.SDK_INT < 30) loadLegacyGenres(context) else emptyMap()

        val out = ArrayList<Song>()
        resolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, selection, args, null)?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val iAlbum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val iAlbumId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val iDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val iData = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val iAdded = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val iSize = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val iTrack = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val iYear = c.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val iMime = c.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
            val iName = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val iGenre = if (Build.VERSION.SDK_INT >= 30) c.getColumnIndex(MediaStore.Audio.Media.GENRE) else -1

            while (c.moveToNext()) {
                val id = c.getLong(iId)
                val path = c.getString(iData) ?: ""
                val parent = File(path).parentFile
                val displayName = c.getString(iName) ?: ""
                val title = c.getString(iTitle)?.takeIf { it.isNotBlank() }
                    ?: displayName.substringBeforeLast('.')
                out += Song(
                    id = id,
                    title = title,
                    artist = c.getString(iArtist) ?: "<unknown>",
                    album = c.getString(iAlbum) ?: "<unknown>",
                    albumId = c.getLong(iAlbumId),
                    duration = c.getLong(iDur),
                    path = path,
                    folderPath = parent?.absolutePath ?: "/",
                    folderName = parent?.name ?: "/",
                    dateAdded = c.getLong(iAdded),
                    size = c.getLong(iSize),
                    track = c.getInt(iTrack) % 1000,
                    year = c.getInt(iYear),
                    genre = (if (iGenre >= 0) c.getString(iGenre) else legacyGenres[id])?.trim()?.takeIf { it.isNotEmpty() },
                    mimeType = c.getString(iMime),
                )
            }
        }
        return out
    }

    @Suppress("DEPRECATION")
    private fun loadLegacyGenres(context: Context): Map<Long, String> {
        val map = HashMap<Long, String>()
        val resolver = context.contentResolver
        runCatching {
            resolver.query(
                MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME), null, null, null
            )?.use { g ->
                while (g.moveToNext()) {
                    val gid = g.getLong(0)
                    val name = g.getString(1) ?: continue
                    resolver.query(
                        MediaStore.Audio.Genres.Members.getContentUri("external", gid),
                        arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID), null, null, null
                    )?.use { mc -> while (mc.moveToNext()) map[mc.getLong(0)] = name }
                }
            }
        }
        return map
    }
}
