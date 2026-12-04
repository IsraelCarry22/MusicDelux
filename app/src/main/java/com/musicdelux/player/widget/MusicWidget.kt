package com.musicdelux.player.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.widget.RemoteViews
import com.musicdelux.player.MainActivity
import com.musicdelux.player.MusicApp
import com.musicdelux.player.R
import com.musicdelux.player.data.Artwork
import com.musicdelux.player.data.ArtworkFetcher
import com.musicdelux.player.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/** Lo que muestra el widget. Se guarda para poder dibujarlo aunque el servicio no esté activo. */
data class WidgetState(
    val songId: Long = -1,
    val title: String = "Music Delux",
    val artist: String = "Toca para reproducir",
    val albumId: Long = 0,
    val coverPath: String? = null,
    val version: Long = 0,
    val playing: Boolean = false,
    val favorite: Boolean = false,
    val progress: Int = 0, // 0..1000
) {
    companion object {
        fun of(song: Song?, playing: Boolean, favorite: Boolean, progress: Int) =
            if (song == null) WidgetState(playing = playing) else WidgetState(
                song.id, song.title, song.displayArtist, song.mediaAlbumId, song.coverPath, song.editVersion,
                playing, favorite, progress,
            )
    }
}

object MusicWidget {
    const val ACTION_PLAY = "com.musicdelux.widget.PLAY"
    const val ACTION_NEXT = "com.musicdelux.widget.NEXT"
    const val ACTION_PREV = "com.musicdelux.widget.PREV"
    const val ACTION_FAV = "com.musicdelux.widget.FAV"
    const val ACTION_CLOSE = "com.musicdelux.widget.CLOSE"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()
    private val cache = HashMap<Kind, Pair<String, Bitmap?>>()

    /** Tipos de widget: grande 4×2, barra 4×1, portada 2×2 y los minimalistas 2×2 y 4×1. */
    enum class Kind(val provider: Class<*>, val layout: Int, val minimal: Boolean = false) {
        BIG(MusicWidgetProvider::class.java, R.layout.widget_player),
        BAR(MusicWidgetBarProvider::class.java, R.layout.widget_bar),
        SQUARE(MusicWidgetSquareProvider::class.java, R.layout.widget_square),
        MINIMAL(MusicWidgetMinimalProvider::class.java, R.layout.widget_minimal, minimal = true),
        MINIMAL_BAR(MusicWidgetMinimalBarProvider::class.java, R.layout.widget_minimal_bar, minimal = true),
    }

    private fun ids(context: Context, kind: Kind): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, kind.provider))

    private fun ids(context: Context): IntArray = ids(context, Kind.BIG)

    fun hasWidgets(context: Context) = Kind.entries.any { ids(context, it).isNotEmpty() }

    private fun coverStyle() = runCatching { MusicApp.instance.container.prefs.widgetCover.value }.getOrDefault(true)

    // ---------- Estado guardado ----------

    private fun prefs(context: Context) = context.getSharedPreferences("widget", Context.MODE_PRIVATE)

    fun save(context: Context, s: WidgetState) {
        prefs(context).edit()
            .putLong("id", s.songId).putString("title", s.title).putString("artist", s.artist)
            .putLong("album", s.albumId).putString("cover", s.coverPath).putLong("ver", s.version)
            .putBoolean("playing", s.playing).putBoolean("fav", s.favorite).putInt("progress", s.progress)
            .apply()
    }

    fun load(context: Context): WidgetState {
        val p = prefs(context)
        if (!p.contains("id")) return WidgetState()
        return WidgetState(
            p.getLong("id", -1), p.getString("title", "Music Delux")!!, p.getString("artist", "")!!,
            p.getLong("album", 0), p.getString("cover", null), p.getLong("ver", 0),
            p.getBoolean("playing", false), p.getBoolean("fav", false), p.getInt("progress", 0),
        )
    }

    // ---------- Dibujo ----------

    fun refresh(context: Context, override: (WidgetState) -> WidgetState = { it }) {
        val st = override(load(context))
        push(context, st)
    }

    fun push(context: Context, state: WidgetState) {
        val app = context.applicationContext
        save(app, state)
        for (kind in Kind.entries) {
            val ids = ids(app, kind)
            if (ids.isEmpty()) continue
            scope.launch {
                mutex.withLock {
                    if (kind.minimal) {
                        // Cada widget minimalista se dibuja a su medida: así nada se recorta.
                        for (id in ids) {
                            val bg = background(app, state, id, kind)
                            val views = buildViews(app, state, bg, kind, true, null, minimalLayout(app, id, kind))
                            AppWidgetManager.getInstance(app).updateAppWidget(id, views)
                        }
                        return@withLock
                    }
                    val cover = coverStyle() || kind == Kind.SQUARE
                    val bg = if (cover) background(app, state, ids.first(), kind) else null
                    val thumb = if (kind == Kind.BAR) thumbnail(app, state) else null
                    val views = buildViews(app, state, bg, kind, cover, thumb)
                    AppWidgetManager.getInstance(app).updateAppWidget(ids, views)
                }
            }
        }
    }

    /** Actualización ligera: solo la barra de progreso. */
    fun pushProgress(context: Context, progress: Int) {
        val ids = ids(context)
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_player)
        views.setProgressBar(R.id.widget_progress, 1000, progress, false)
        AppWidgetManager.getInstance(context).partiallyUpdateAppWidget(ids, views)
        prefs(context).edit().putInt("progress", progress).apply()
    }

    private fun pending(context: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context, code, Intent(context, MusicWidgetProvider::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** Diseño del minimalista según el alto real: normal o compacto (y sin artista si es muy bajo). */
    private data class MinimalLayout(val layout: Int, val showArtist: Boolean)

    private fun minimalLayout(context: Context, widgetId: Int, kind: Kind): MinimalLayout {
        if (kind != Kind.MINIMAL) return MinimalLayout(kind.layout, true)
        val o = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
        val hDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 170
        return when {
            hDp >= 168 -> MinimalLayout(R.layout.widget_minimal, true)
            hDp >= 142 -> MinimalLayout(R.layout.widget_minimal_compact, true)
            else -> MinimalLayout(R.layout.widget_minimal_compact, false)
        }
    }

    private fun buildViews(
        context: Context, s: WidgetState, bg: Bitmap?, kind: Kind, cover: Boolean, thumb: Bitmap?,
        minimal: MinimalLayout? = null,
    ): RemoteViews {
        val v = RemoteViews(context.packageName, minimal?.layout ?: kind.layout)
        if (bg != null) v.setImageViewBitmap(R.id.widget_bg, bg) else v.setImageViewResource(R.id.widget_bg, android.R.color.transparent)
        if (kind.minimal) {
            // Minimalista: fondo propio, sin favorito ni progreso; botones rellenos.
            v.setInt(R.id.widget_root, "setBackgroundResource", if (bg != null) android.R.color.transparent else R.drawable.widget_minimal_bg)
            v.setTextViewText(R.id.widget_title, s.title)
            v.setTextViewText(R.id.widget_artist, s.artist)
            v.setViewVisibility(R.id.widget_artist, if (minimal?.showArtist != false) android.view.View.VISIBLE else android.view.View.GONE)
            v.setImageViewResource(R.id.widget_play, if (s.playing) R.drawable.ic_w_pause_solid else R.drawable.ic_w_play_solid)
            v.setOnClickPendingIntent(R.id.widget_play, pending(context, ACTION_PLAY, 1))
            v.setOnClickPendingIntent(R.id.widget_next, pending(context, ACTION_NEXT, 2))
            v.setOnClickPendingIntent(R.id.widget_prev, pending(context, ACTION_PREV, 3))
            v.setOnClickPendingIntent(R.id.widget_root, openApp(context))
            return v
        }
        v.setInt(R.id.widget_root, "setBackgroundResource", if (cover) R.drawable.widget_fallback_bg else R.drawable.widget_glass_bg)
        if (kind == Kind.BAR) {
            if (thumb != null) v.setImageViewBitmap(R.id.widget_cover, thumb) else v.setImageViewResource(R.id.widget_cover, R.drawable.ic_w_note)
        }
        v.setTextViewText(R.id.widget_title, s.title)
        v.setTextViewText(R.id.widget_artist, s.artist)
        v.setImageViewResource(R.id.widget_play, if (s.playing) R.drawable.ic_w_pause else R.drawable.ic_w_play)
        v.setImageViewResource(R.id.widget_fav, if (s.favorite) R.drawable.ic_w_fav else R.drawable.ic_w_fav_border)
        v.setOnClickPendingIntent(R.id.widget_play, pending(context, ACTION_PLAY, 1))
        v.setOnClickPendingIntent(R.id.widget_next, pending(context, ACTION_NEXT, 2))
        v.setOnClickPendingIntent(R.id.widget_fav, pending(context, ACTION_FAV, 4))
        if (kind != Kind.SQUARE) v.setOnClickPendingIntent(R.id.widget_prev, pending(context, ACTION_PREV, 3))
        if (kind == Kind.BIG) {
            v.setProgressBar(R.id.widget_progress, 1000, s.progress, false)
            v.setOnClickPendingIntent(R.id.widget_close, pending(context, ACTION_CLOSE, 5))
        }
        v.setOnClickPendingIntent(R.id.widget_root, openApp(context))
        return v
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 6, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Tamaño del widget en píxeles según lo que reporta el launcher. */
    private fun sizePx(context: Context, widgetId: Int): Pair<Int, Int> {
        val o: Bundle = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId)
        val d = context.resources.displayMetrics.density
        val wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 320
        val hDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 160
        // Se descuenta el margen del widget (arriba/abajo y a los lados): el fondo se dibuja a la medida de la tarjeta.
        val res = context.resources
        var w = (wDp * d).roundToInt() - 2 * res.getDimensionPixelSize(R.dimen.widget_inset_h)
        var h = (hDp * d).roundToInt() - 2 * res.getDimensionPixelSize(R.dimen.widget_inset_v)
        w = max(1, w); h = max(1, h)
        // Limitar memoria (las RemoteViews tienen tope de tamaño).
        val scale = minOf(1f, 760f / w)
        w = max(1, (w * scale).roundToInt()); h = max(1, (h * scale).roundToInt())
        return w to h
    }

    private fun artworkOf(s: WidgetState) = Artwork(
        s.songId,
        ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, s.songId),
        ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), s.albumId),
        s.coverPath, s.version,
    )

    private suspend fun background(context: Context, s: WidgetState, widgetId: Int, kind: Kind): Bitmap? {
        if (s.songId < 0) return null
        val (w, h) = sizePx(context, widgetId)
        val key = "${s.songId}:${s.version}:$w:$h"
        cache[kind]?.let { (k, b) -> if (k == key) return b }
        val d = context.resources.displayMetrics.density
        val bmp = withContext(Dispatchers.IO) {
            val cover = ArtworkFetcher.load(context, artworkOf(s), 640)
            val radius = 24f * d * (w / (d * 320f)).coerceIn(0.6f, 1f)
            when {
                kind.minimal -> renderBlurred(cover, w, h, 28f * d * (w / (d * 160f)).coerceIn(0.7f, 1f))
                kind == Kind.SQUARE -> renderSquare(cover, w, h, 22f * d)
                else -> render(cover, w, h, radius)
            }
        }
        cache[kind] = key to bmp
        return bmp
    }

    private var thumbKey: String? = null
    private var thumbBmp: Bitmap? = null

    /** Portada pequeña con esquinas redondeadas (widget barra). */
    private suspend fun thumbnail(context: Context, s: WidgetState): Bitmap? {
        if (s.songId < 0) return null
        val key = "${s.songId}:${s.version}"
        if (key == thumbKey) return thumbBmp
        val bmp = withContext(Dispatchers.IO) {
            val cover = ArtworkFetcher.load(context, artworkOf(s), 160) ?: return@withContext null
            val size = 132
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val cv = Canvas(out)
            cv.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), 22f, 22f, Path.Direction.CW) })
            cv.drawBitmap(Bitmap.createScaledBitmap(cover, size, size, true), 0f, 0f, null)
            out
        }
        thumbKey = key; thumbBmp = bmp
        return bmp
    }

    /**
     * Widgets minimalistas: la portada estirada a todo el widget y muy difuminada, con el centro
     * más oscuro para que el título, el artista y los botones se lean bien.
     */
    private fun renderBlurred(cover: Bitmap?, w: Int, h: Int, radius: Float): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        cv.clipPath(Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) })
        if (cover == null) {
            cv.drawRect(rect, Paint().apply {
                shader = LinearGradient(0f, 0f, 0f, h.toFloat(), 0xFF3A3631.toInt(), 0xFF1B1A19.toInt(), Shader.TileMode.CLAMP)
            })
            return out
        }
        // Difuminado: reducir mucho, desenfocar la miniatura y volver a estirarla (suave y barato).
        val tw = 40
        val th = max(1, (tw * h / w.toFloat()).roundToInt()).coerceAtMost(80)
        val tiny = boxBlur(Bitmap.createScaledBitmap(cover, tw, th, true), 3, 3)
        val mid = Bitmap.createScaledBitmap(tiny, tw * 4, th * 4, true)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        cv.drawBitmap(mid, null, rect, paint)
        cv.drawColor(0x33000000) // un poco más oscuro en general
        cv.drawRect(rect, Paint().apply {
            shader = android.graphics.RadialGradient(
                w / 2f, h / 2f, max(w, h) * 0.6f,
                intArrayOf(0x8C000000.toInt(), 0x40000000, 0x14000000), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
            )
        })
        tiny.recycle(); mid.recycle()
        return out
    }

    /** Desenfoque de caja (varias pasadas ≈ gaussiano) sobre una miniatura. */
    private fun boxBlur(src: Bitmap, r: Int, passes: Int): Bitmap {
        val w = src.width; val h = src.height
        val px = IntArray(w * h).also { src.getPixels(it, 0, w, 0, 0, w, h) }
        val tmp = IntArray(w * h)
        fun pass(input: IntArray, output: IntArray, horizontal: Boolean) {
            val len = if (horizontal) w else h
            val lines = if (horizontal) h else w
            for (line in 0 until lines) {
                for (i in 0 until len) {
                    var a = 0; var rr = 0; var g = 0; var b = 0; var n = 0
                    for (k in -r..r) {
                        val j = (i + k).coerceIn(0, len - 1)
                        val c = if (horizontal) input[line * w + j] else input[j * w + line]
                        a += c ushr 24; rr += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF; n++
                    }
                    val idx = if (horizontal) line * w + i else i * w + line
                    output[idx] = ((a / n) shl 24) or ((rr / n) shl 16) or ((g / n) shl 8) or (b / n)
                }
            }
        }
        repeat(passes) {
            pass(px, tmp, true); pass(tmp, px, false)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    /** Portada nítida a todo el widget con sombra abajo para el texto. */
    private fun renderSquare(cover: Bitmap?, w: Int, h: Int, radius: Float): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        cv.clipPath(Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) })
        if (cover == null) {
            cv.drawRect(rect, Paint().apply {
                shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), 0xFF2A1840.toInt(), 0xFFE8543C.toInt(), Shader.TileMode.CLAMP)
            })
            return out
        }
        cv.drawBitmap(Bitmap.createScaledBitmap(cover, w, h, true), 0f, 0f, null)
        cv.drawRect(rect, Paint().apply {
            shader = LinearGradient(0f, h * 0.45f, 0f, h.toFloat(), 0x00000000, 0xCC000000.toInt(), Shader.TileMode.CLAMP)
        })
        cv.drawRect(rect, Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h * 0.3f, 0x66000000, 0x00000000, Shader.TileMode.CLAMP)
        })
        return out
    }

    /**
     * Portada estirada a todo el widget. A la izquierda se ve difuminada y oscura (para leer el texto)
     * y se vuelve nítida hacia la derecha.
     */
    private fun render(cover: Bitmap?, w: Int, h: Int, radius: Float): Bitmap {
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(out)
        val rect = RectF(0f, 0f, w.toFloat(), h.toFloat())
        cv.clipPath(Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) })

        if (cover == null) {
            cv.drawRect(rect, Paint().apply {
                shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), 0xFF2A1840.toInt(), 0xFFE8543C.toInt(), Shader.TileMode.CLAMP)
            })
            return out
        }
        val sharp = Bitmap.createScaledBitmap(cover, w, h, true) // estirada a propósito
        val tiny = Bitmap.createScaledBitmap(cover, max(1, w / 28), max(1, h / 28), true)
        val blurred = Bitmap.createScaledBitmap(tiny, w, h, true)
        cv.drawBitmap(blurred, 0f, 0f, null)

        // Capa nítida que aparece gradualmente de izquierda a derecha.
        val layer = cv.saveLayer(rect, null)
        cv.drawBitmap(sharp, 0f, 0f, null)
        cv.drawRect(rect, Paint().apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), 0f, intArrayOf(0x00000000, 0xFF000000.toInt()), floatArrayOf(0.15f, 0.8f), Shader.TileMode.CLAMP)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        })
        cv.restoreToCount(layer)

        // Sombra para que el texto y los botones se lean bien.
        cv.drawRect(rect, Paint().apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), 0f, intArrayOf(0xB3000000.toInt(), 0x59000000, 0x1A000000), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        })
        cv.drawRect(rect, Paint().apply {
            shader = LinearGradient(0f, h * 0.55f, 0f, h.toFloat(), 0x00000000, 0x80000000.toInt(), Shader.TileMode.CLAMP)
        })
        if (tiny !== cover) tiny.recycle()
        return out
    }
}

open class MusicWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        MusicWidget.refresh(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        MusicWidget.refresh(context) // el tamaño cambió: redibuja la portada
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val c = (context.applicationContext as MusicApp).container
        when (intent.action) {
            MusicWidget.ACTION_PLAY -> { c.ensureLibrary(); c.player.togglePlay() }
            MusicWidget.ACTION_NEXT -> { c.ensureLibrary(); c.player.next() }
            MusicWidget.ACTION_PREV -> { c.ensureLibrary(); c.player.previous() }
            MusicWidget.ACTION_CLOSE -> c.player.stop()
            MusicWidget.ACTION_FAV -> {
                val id = MusicWidget.load(context).songId
                if (id < 0) return
                val pending = goAsync()
                c.scope.launch {
                    try {
                        val nowFav = c.repository.toggleFavoriteNow(id)
                        MusicWidget.refresh(context) { it.copy(favorite = nowFav) }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}

/** Widget 4×1 (barra compacta). */
class MusicWidgetBarProvider : MusicWidgetProvider()

/** Widget 2×2 (portada completa). */
class MusicWidgetSquareProvider : MusicWidgetProvider()

/** Widget minimalista 2×2: portada difuminada, título, artista y controles. */
class MusicWidgetMinimalProvider : MusicWidgetProvider()

/** Widget minimalista 4×1. */
class MusicWidgetMinimalBarProvider : MusicWidgetProvider()
