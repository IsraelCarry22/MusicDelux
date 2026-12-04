package com.musicdelux.player.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.Size
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.imageLoader
import coil.key.Keyer
import coil.request.ImageRequest
import coil.request.Options
import coil.request.SuccessResult
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException

/** Carga portadas locales: miniatura de MediaStore o imagen incrustada en el archivo. */
class ArtworkFetcher(
    private val data: Artwork,
    private val options: Options,
    private val context: Context,
) : Fetcher {

    override suspend fun fetch(): FetchResult = withContext(Dispatchers.IO) {
        val bmp = load(context, data, 640) ?: throw FileNotFoundException("Sin portada")
        DrawableResult(BitmapDrawable(context.resources, bmp), isSampled = true, dataSource = DataSource.DISK)
    }

    class Factory(private val context: Context) : Fetcher.Factory<Artwork> {
        override fun create(data: Artwork, options: Options, imageLoader: ImageLoader): Fetcher =
            ArtworkFetcher(data, options, context)
    }

    companion object {
        fun load(context: Context, art: Artwork, size: Int): Bitmap? {
            art.coverPath?.let { path ->
                runCatching {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(path, bounds)
                    var sample = 1
                    while (bounds.outWidth / (sample * 2) >= size) sample *= 2
                    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
                }.getOrNull()?.let { return it }
            }
            if (Build.VERSION.SDK_INT >= 29) {
                runCatching {
                    return context.contentResolver.loadThumbnail(art.songUri, Size(size, size), null)
                }
            } else {
                runCatching {
                    context.contentResolver.openInputStream(art.albumArtUri)?.use { s ->
                        BitmapFactory.decodeStream(s)?.let { return it }
                    }
                }
            }
            return runCatching {
                val mmr = MediaMetadataRetriever()
                try {
                    mmr.setDataSource(context, art.songUri)
                    val bytes = mmr.embeddedPicture ?: return null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    var sample = 1
                    while (bounds.outWidth / (sample * 2) >= size) sample *= 2
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                } finally {
                    mmr.release()
                }
            }.getOrNull()
        }
    }
}

class ArtworkKeyer : Keyer<Artwork> {
    override fun key(data: Artwork, options: Options) = "art:${data.songId}:${data.version}"
}

/** Color dominante oscuro de la portada, para fondos dinámicos. */
suspend fun extractArtworkColor(context: Context, art: Artwork): Int? {
    val req = ImageRequest.Builder(context).data(art).size(160).allowHardware(false).build()
    val result = context.imageLoader.execute(req) as? SuccessResult ?: return null
    val bmp = result.drawable.toBitmap()
    return withContext(Dispatchers.Default) {
        val p = Palette.from(bmp).generate()
        (p.darkVibrantSwatch ?: p.vibrantSwatch ?: p.darkMutedSwatch ?: p.dominantSwatch)?.rgb
    }
}
