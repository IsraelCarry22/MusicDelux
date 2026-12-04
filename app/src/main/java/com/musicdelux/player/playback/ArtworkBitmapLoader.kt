package com.musicdelux.player.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.musicdelux.player.data.ArtworkFetcher
import com.musicdelux.player.data.Song
import java.io.FileNotFoundException
import java.util.concurrent.Executors

/**
 * Carga la portada para la notificación y los controles multimedia del sistema usando
 * el mismo cargador que la app (miniatura de MediaStore, imagen incrustada o portada personalizada).
 */
@OptIn(UnstableApi::class)
class ArtworkBitmapLoader(
    private val context: Context,
    private val songById: (Long) -> Song?,
) : BitmapLoader {

    private val executor = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor())

    override fun supportsMimeType(mimeType: String): Boolean = true

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = executor.submit<Bitmap> {
        BitmapFactory.decodeByteArray(data, 0, data.size) ?: throw FileNotFoundException("Imagen inválida")
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = executor.submit<Bitmap> {
        if (uri.scheme == "file") BitmapFactory.decodeFile(uri.path) ?: throw FileNotFoundException(uri.toString())
        else context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            ?: throw FileNotFoundException(uri.toString())
    }

    override fun loadBitmapFromMetadata(metadata: MediaMetadata): ListenableFuture<Bitmap>? {
        val id = metadata.extras?.getLong(EXTRA_SONG_ID, -1L) ?: -1L
        val song = if (id >= 0) songById(id) else null
        if (song == null) {
            return metadata.artworkUri?.let { loadBitmap(it) }
        }
        return executor.submit<Bitmap> {
            val cover = ArtworkFetcher.load(context, song.artwork, 720) ?: throw FileNotFoundException("Sin portada")
            widen(cover)
        }
    }

    /**
     * Portada para el reproductor de la notificación: la misma foto ampliada (sin deformarla) para
     * que cubra los bordes laterales. Se recorta solo arriba y abajo, como un zoom; no se ajusta al
     * tamaño exacto del widget ni se pone otra imagen de fondo.
     */
    private fun widen(cover: Bitmap): Bitmap {
        val w = cover.width
        val h = cover.height
        if (h <= 0 || w <= 0 || w >= h * WIDE_RATIO) return cover
        val cropH = (w / WIDE_RATIO).toInt().coerceAtLeast(1)
        return Bitmap.createBitmap(cover, 0, (h - cropH) / 2, w, cropH)
    }

    private companion object {
        /** Proporción del panel multimedia de Android (ancho / alto). */
        const val WIDE_RATIO = 2f
    }

    @Suppress("unused")
    private fun failed(): ListenableFuture<Bitmap> = Futures.immediateFailedFuture(FileNotFoundException())
}
