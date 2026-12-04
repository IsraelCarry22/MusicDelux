package com.musicdelux.player.data

import android.content.Context
import android.media.MediaScannerConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.TagOptionSingleton
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.File
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Escribe las etiquetas editadas (y la portada personalizada) dentro del archivo de audio,
 * para que se vean en cualquier reproductor.
 *
 * Se trabaja sobre una copia temporal: si algo falla, el archivo original no se toca.
 * El permiso de escritura (Android 10+) lo pide la UI antes de llamar a [write].
 */
object TagWriter {
    init {
        TagOptionSingleton.getInstance().isAndroid = true
        Logger.getLogger("org.jaudiotagger").level = Level.OFF
    }

    private val SUPPORTED = setOf("mp3", "flac", "ogg", "m4a", "mp4", "aac", "wma", "wav", "aif", "aiff", "dsf")

    fun isSupported(song: Song) = song.path.substringAfterLast('.', "").lowercase() in SUPPORTED

    sealed class Result {
        data object Ok : Result()
        data object Unsupported : Result()
        /** Android 10: hay que pedir permiso al usuario para este archivo. */
        data class NeedsPermission(val error: android.app.RecoverableSecurityException) : Result()
        data class Failed(val message: String) : Result()
    }

    suspend fun write(context: Context, song: Song): Result = withContext(Dispatchers.IO) {
        if (!isSupported(song)) return@withContext Result.Unsupported
        val ext = song.path.substringAfterLast('.').lowercase()
        val tmp = File(context.cacheDir, "tagwrite_${song.id}.$ext")
        try {
            context.contentResolver.openInputStream(song.uri)?.use { input ->
                tmp.outputStream().use { input.copyTo(it) }
            } ?: return@withContext Result.Failed("No se pudo leer el archivo")

            val audio = AudioFileIO.read(tmp)
            val tag = audio.tagOrCreateAndSetDefault
            fun set(key: FieldKey, value: String?) {
                if (value.isNullOrBlank() || value == "<unknown>") return
                runCatching { tag.setField(key, value) }
            }
            set(FieldKey.TITLE, song.title)
            set(FieldKey.ARTIST, song.artist)
            set(FieldKey.ALBUM, song.album)
            set(FieldKey.GENRE, song.genre)
            if (song.year > 0) set(FieldKey.YEAR, song.year.toString())
            if (song.track > 0) set(FieldKey.TRACK, (song.track % 1000).toString())
            song.coverPath?.let { File(it) }?.takeIf { it.exists() }?.let { cover ->
                runCatching {
                    tag.deleteArtworkField()
                    tag.setField(ArtworkFactory.createArtworkFromFile(cover))
                }
            }
            audio.commit()

            // Copia de vuelta al archivo real.
            try {
                context.contentResolver.openOutputStream(song.uri, "wt")?.use { out ->
                    tmp.inputStream().use { it.copyTo(out) }
                } ?: return@withContext Result.Failed("No se pudo escribir el archivo")
            } catch (e: SecurityException) {
                if (android.os.Build.VERSION.SDK_INT == 29 && e is android.app.RecoverableSecurityException) {
                    return@withContext Result.NeedsPermission(e)
                }
                return@withContext Result.Failed("Sin permiso para modificar el archivo")
            }
            MediaScannerConnection.scanFile(context, arrayOf(song.path), null, null)
            Result.Ok
        } catch (e: Exception) {
            Result.Failed(e.message ?: e.javaClass.simpleName)
        } finally {
            tmp.delete()
        }
    }
}
