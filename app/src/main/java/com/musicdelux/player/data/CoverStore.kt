package com.musicdelux.player.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File

/** Guarda portadas personalizadas dentro de la app (redimensionadas a 1000 px máx.). */
object CoverStore {
    fun save(context: Context, songId: Long, image: Uri): File? = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(image)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1000) sample *= 2
        val bmp = resolver.openInputStream(image)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val dir = File(context.filesDir, "covers").apply { mkdirs() }
        val file = File(dir, "${songId}_${System.currentTimeMillis()}.jpg")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        file
    }.getOrNull()

    /**
     * Guarda una imagen descargada (bytes) como portada, hasta [maxPx] de lado.
     * Devuelve el archivo y su resolución real, o null si no es una imagen válida o es muy pequeña.
     */
    fun saveBytes(context: Context, name: String, bytes: ByteArray, maxPx: Int = 1500, minPx: Int = 200): Pair<File, Int>? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val side = minOf(bounds.outWidth, bounds.outHeight)
        if (side < minPx) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val dir = File(context.filesDir, "covers").apply { mkdirs() }
        val file = File(dir, "${name}_${System.currentTimeMillis()}.jpg")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        val res = minOf(bmp.width, bmp.height)
        bmp.recycle()
        file to res
    }.getOrNull()

    /** Lado menor de la portada que la canción tiene ahora (personalizada o incrustada); -1 si no tiene. */
    fun currentResolution(context: Context, song: Song): Int {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        song.coverPath?.let { path ->
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth > 0) return minOf(bounds.outWidth, bounds.outHeight)
        }
        return runCatching {
            val mmr = android.media.MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, song.uri)
                val bytes = mmr.embeddedPicture ?: return@runCatching -1
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth > 0) minOf(bounds.outWidth, bounds.outHeight) else -1
            } finally {
                mmr.release()
            }
        }.getOrDefault(-1)
    }
}
