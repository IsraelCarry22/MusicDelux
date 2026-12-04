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
     * Fondo para el reproductor de la notificación: una imagen apaisada donde la portada va en el
     * centro tal cual (mismo tamaño, sin recortar ni deformar) y los bordes laterales se rellenan
     * con la misma portada estirada a lo ancho. Así no quedan franjas vacías a los lados.
     */
    private fun widen(cover: Bitmap): Bitmap {
        val h = cover.height
        val w = cover.width
        if (h <= 0 || w <= 0 || w >= h * 1.6f) return cover
        val outW = (h * WIDE_RATIO).toInt()
        val out = Bitmap.createBitmap(outW, h, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        // Fondo: la portada estirada solo a lo ancho para cubrir los laterales.
        canvas.drawBitmap(cover, null, android.graphics.Rect(0, 0, outW, h), paint)
        // Encima, la portada original en el centro, sin cambiar su tamaño.
        canvas.drawBitmap(cover, (outW - w) / 2f, 0f, paint)
        return out
    }

    private companion object {
        /** Proporción del panel multimedia de Android (ancho / alto). */
        const val WIDE_RATIO = 2f
    }

    @Suppress("unused")
    private fun failed(): ListenableFuture<Bitmap> = Futures.immediateFailedFuture(FileNotFoundException())
}
