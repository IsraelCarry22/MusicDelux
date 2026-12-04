package com.musicdelux.player.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Iconos propios de Music Delux: trazo fino (1.6), puntas redondeadas y formas simples.
 * Los de reproducción (play, pausa, saltar) y el corazón lleno van rellenos para que se lean rápido.
 */
object Md {
    private const val STROKE = 1.6f

    private class Part(val d: String, val fill: Boolean, val stroke: Boolean)

    private fun s(d: String) = Part(d, fill = false, stroke = true)
    private fun f(d: String) = Part(d, fill = true, stroke = false)
    private fun fs(d: String) = Part(d, fill = true, stroke = true)

    private fun n(v: Float) = if (v == v.toInt().toFloat()) v.toInt().toString() else "%.2f".format(java.util.Locale.US, v)

    private fun circle(cx: Float, cy: Float, r: Float) =
        "M${n(cx - r)} ${n(cy)}a${n(r)} ${n(r)} 0 1 0 ${n(2 * r)} 0a${n(r)} ${n(r)} 0 1 0 ${n(-2 * r)} 0Z"

    private fun rect(x: Float, y: Float, w: Float, h: Float, r: Float): String {
        val a = "a${n(r)} ${n(r)} 0 0 1"
        return "M${n(x + r)} ${n(y)}h${n(w - 2 * r)}$a ${n(r)} ${n(r)}v${n(h - 2 * r)}$a ${n(-r)} ${n(r)}" +
            "h${n(-(w - 2 * r))}$a ${n(-r)} ${n(-r)}v${n(-(h - 2 * r))}$a ${n(r)} ${n(-r)}Z"
    }

    private fun icon(name: String, vararg parts: Part): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        parts.forEach { p ->
            b.addPath(
                pathData = addPathNodes(p.d),
                fill = if (p.fill) SolidColor(Color.White) else null,
                stroke = if (p.stroke) SolidColor(Color.White) else null,
                strokeLineWidth = STROKE,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }

    private const val HEART =
        "M12 19.8c-.3 0-7.8-4.3-8.9-9.1C2.4 7.6 4.3 5 7.2 5c2 0 3.4 1.2 4.8 2.9C13.4 6.2 14.8 5 16.8 5c2.9 0 4.8 2.6 4.1 5.7-1.1 4.8-8.6 9.1-8.9 9.1Z"
    private const val EYE = "M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12Z"
    private const val TRASH =
        "M4.5 7h15M10 11v5.5M14 11v5.5M6.5 7l.8 11.6c.1 1 .8 1.6 1.8 1.6h5.8c1 0 1.7-.6 1.8-1.6L17.5 7M9.5 7V4.8c0-.4.3-.8.8-.8h3.4c.5 0 .8.4.8.8V7"
    private const val LINES3 = "M4 6.5h12M4 11.5h12M4 16.5h7"

    // ---- Reproducción ----
    val PlayArrow by lazy { icon("Play", fs("M8 5.6v12.8c0 .8.9 1.3 1.6.9l10-6.4c.6-.4.6-1.3 0-1.7l-10-6.4C8.9 4.3 8 4.8 8 5.6Z")) }
    val Pause by lazy { icon("Pause", f(rect(6.5f, 5f, 3.6f, 14f, 1.3f)), f(rect(13.9f, 5f, 3.6f, 14f, 1.3f))) }
    val SkipNext by lazy { icon("Next", fs("M5.5 6.3v11.4c0 .7.8 1.1 1.4.7l8.4-5.7c.5-.4.5-1.1 0-1.5L6.9 5.6c-.6-.4-1.4 0-1.4.7Z"), s("M18.5 5.5v13")) }
    val SkipPrevious by lazy { icon("Prev", fs("M18.5 6.3v11.4c0 .7-.8 1.1-1.4.7l-8.4-5.7c-.5-.4-.5-1.1 0-1.5l8.4-5.6c.6-.4 1.4 0 1.4.7Z"), s("M5.5 5.5v13")) }
    val Shuffle by lazy { icon("Shuffle", s("M16 4h4v4M4 19.5 20 4M20 16v4h-4M14.5 14.5 20 20M4 4.5l5 5")) }
    val Repeat by lazy { icon("Repeat", s("M17 3l3 3-3 3M4 11v-1a4 4 0 0 1 4-4h12M7 21l-3-3 3-3M20 13v1a4 4 0 0 1-4 4H4")) }
    val AllInclusive by lazy { icon("Infinity", s("M12 12c-2-2.7-3.6-4-5.3-4a4 4 0 0 0 0 8c1.7 0 3.3-1.3 5.3-4zm0 0c2 2.7 3.6 4 5.3 4a4 4 0 0 0 0-8c-1.7 0-3.3 1.3-5.3 4z")) }
    val Lock by lazy { icon("Lock", s("M7 11V8a5 5 0 0 1 10 0v3M6.5 11h11a1.5 1.5 0 0 1 1.5 1.5v6a1.5 1.5 0 0 1-1.5 1.5h-11A1.5 1.5 0 0 1 5 18.5v-6A1.5 1.5 0 0 1 6.5 11zM12 14.5v2.5")) }
    val RepeatOne by lazy { icon("RepeatOne", s("M17 3l3 3-3 3M4 11v-1a4 4 0 0 1 4-4h12M7 21l-3-3 3-3M20 13v1a4 4 0 0 1-4 4H4M11 10.8l1.3-.8v4.5")) }
    val Replay by lazy { icon("Replay", s("M3.5 4.5v4.5H8M3.9 9A8.5 8.5 0 1 1 3.6 14")) }
    val Refresh by lazy { icon("Refresh", s("M20.5 4.5v4.5H16M20.1 9A8.5 8.5 0 1 0 20.4 14")) }

    private const val TEN = "M8.8 10.4l1.4-.9v5.5"
    val Replay10 by lazy { icon("Back10", s("M3.5 4.5v4.5H8M3.9 9A8.5 8.5 0 1 1 3.6 14"), s(TEN), s(rect(12.4f, 9.5f, 3.4f, 5.5f, 1.7f))) }
    val Forward10 by lazy { icon("Fwd10", s("M20.5 4.5v4.5H16M20.1 9A8.5 8.5 0 1 0 20.4 14"), s(TEN), s(rect(12.4f, 9.5f, 3.4f, 5.5f, 1.7f))) }

    // ---- Biblioteca ----
    val MusicNote by lazy { icon("Note", s("M10 17.5V4.5l8 2.5"), s(circle(7.2f, 17.5f, 2.8f))) }
    val LibraryMusic by lazy { icon("Library", s("M9 17.5V5.5l11-2v12"), s(circle(6.5f, 17.5f, 2.5f)), s(circle(17.5f, 15.5f, 2.5f))) }
    val Album by lazy { icon("Album", s(circle(12f, 12f, 8.5f)), s(circle(12f, 12f, 2.2f))) }
    val Person by lazy { icon("Person", s(circle(12f, 8f, 3.8f)), s("M4.5 20c.6-3.6 3.7-6 7.5-6s6.9 2.4 7.5 6")) }
    val Folder by lazy { icon("Folder", s("M3.5 7.5c0-1.1.9-2 2-2h3.8l2.2 2.4h7c1.1 0 2 .9 2 2v7.6c0 1.1-.9 2-2 2h-13c-1.1 0-2-.9-2-2Z")) }
    val Category by lazy {
        icon("Genres", s(circle(7.5f, 7.5f, 3.3f)), s(rect(13.5f, 4.2f, 6.6f, 6.6f, 1.5f)),
            s(rect(3.9f, 13.2f, 6.6f, 6.6f, 1.5f)), s(circle(16.8f, 16.5f, 3.3f)))
    }
    val QueueMusic by lazy { icon("Queue", s(LINES3), s("M19 16.5V8.5l2.5 1"), s(circle(17f, 16.8f, 2f))) }
    val PlaylistPlay by lazy { icon("PlaylistPlay", s(LINES3), fs("M15 13.8v5.4c0 .4.4.6.7.4l4-2.7c.3-.2.3-.6 0-.8l-4-2.7c-.3-.2-.7 0-.7.4Z")) }
    val PlaylistAdd by lazy { icon("PlaylistAdd", s(LINES3), s("M18 13.5v7M14.5 17h7")) }
    val Favorite by lazy { icon("Fav", fs(HEART)) }
    val FavoriteBorder by lazy { icon("FavBorder", s(HEART)) }
    val GraphicEq by lazy { icon("Eq", s("M4 10v4M8 6.5v11M12 3.5v17M16 7.5v9M20 10v4")) }
    val Equalizer get() = GraphicEq
    val Headphones by lazy { icon("Headphones", s("M4 18v-6a8 8 0 0 1 16 0v6"), s(rect(4f, 14f, 3.6f, 6f, 1.5f)), s(rect(16.4f, 14f, 3.6f, 6f, 1.5f))) }
    val Lyrics by lazy { icon("Lyrics", s("M5.5 4.5h13c1.1 0 2 .9 2 2v8c0 1.1-.9 2-2 2H10l-4.5 3.5v-3.5h0c-1.1 0-2-.9-2-2v-8c0-1.1.9-2 2-2ZM8 9h8M8 12h5")) }
    val TrendingUp by lazy { icon("Trending", s("M3.5 17 9 11.5l4 4 7.5-7.5M15 8h5.5v5.5")) }
    val Image by lazy { icon("Image", s(rect(3.5f, 4.5f, 17f, 15f, 3f)), s(circle(9f, 9.8f, 1.6f)), s("M20.5 15.5 16 11l-8.5 8.5")) }
    val LocalOffer by lazy { icon("Tag", s("M3.8 12.3V5.3c0-.8.7-1.5 1.5-1.5h7l8.4 8.4c.6.6.6 1.5 0 2.1l-6.4 6.4c-.6.6-1.5.6-2.1 0Z"), s(circle(8.3f, 8.3f, 1.3f))) }

    // ---- Navegación y acciones ----
    val Search by lazy { icon("Search", s(circle(11f, 11f, 6.5f)), s("M20 20l-4.2-4.2")) }
    val ArrowBack by lazy { icon("Back", s("M19 12H5M11 6l-6 6 6 6")) }
    val Forward by lazy { icon("Forward", s("M5 12h14M13 6l6 6-6 6")) }
    val KeyboardArrowDown by lazy { icon("Down", s("M6 9.5l6 6 6-6")) }
    val Download by lazy { icon("Download", s("M12 4v11M7 10.5l5 5 5-5M5 19.5h14")) }
    val KeyboardArrowRight by lazy { icon("Right", s("M9.5 6l6 6-6 6")) }
    val AccountTree by lazy { icon("Tree", s("M4 4.5h6v4H4zM14 10h6v4h-6zM14 16.5h6v4h-6zM7 8.5V18.5h7M7 12h7")) }
    val ViewList by lazy { icon("List", s("M8 6.5h12M8 12h12M8 17.5h12M4 6.5h.01M4 12h.01M4 17.5h.01")) }
    val KeyboardArrowUp by lazy { icon("Up", s("M6 14.5l6-6 6 6")) }
    val ArrowDropDown by lazy { icon("DropDown", fs("M8.5 10.5h7L12 14.5Z")) }
    val Language by lazy {
        icon("Language", s(circle(12f, 12f, 8.5f)), s("M3.5 12h17M12 3.5c-2.6 2.4-3.6 5.3-3.6 8.5s1 6.1 3.6 8.5M12 3.5c2.6 2.4 3.6 5.3 3.6 8.5s-1 6.1-3.6 8.5"))
    }
    val DragHandle by lazy { icon("DragHandle", s("M5 9h14M5 15h14")) }
    val Close by lazy { icon("Close", s("M6.5 6.5l11 11M17.5 6.5l-11 11")) }
    val Check by lazy { icon("Check", s("M5 12.5l4.5 4.5L19 7.5")) }
    val Add by lazy { icon("Add", s("M12 5v14M5 12h14")) }
    val MoreHoriz by lazy { icon("More", f(circle(5.5f, 12f, 1.4f)), f(circle(12f, 12f, 1.4f)), f(circle(18.5f, 12f, 1.4f))) }
    val MoreVert by lazy { icon("MoreV", f(circle(12f, 5.5f, 1.4f)), f(circle(12f, 12f, 1.4f)), f(circle(12f, 18.5f, 1.4f))) }
    val Sort by lazy { icon("Sort", s("M4 6.5h9M4 12h6M4 17.5h3M17.5 5v14M14.5 16l3 3 3-3")) }
    val FilterList by lazy { icon("Filter", s("M4 7h16M7 12h10M10 17h4")) }
    val FilterListOff by lazy { icon("FilterOff", s("M4 7h16M7 12h10M10 17h4M4 3.5l16 17")) }
    val Tune by lazy {
        icon("Tune", s("M4 7h8.5M17.5 7H20M4 17h2.5M11.5 17H20"), s(circle(15f, 7f, 2.3f)), s(circle(9f, 17f, 2.3f)))
    }
    val Edit by lazy { icon("Edit", s("M4.5 19.5h3.8L19 8.8a2 2 0 0 0 0-2.8l-1-1a2 2 0 0 0-2.8 0L4.5 15.7ZM13.5 6.5l4 4")) }
    val Delete by lazy { icon("Delete", s(TRASH)) }
    val DeleteOutline get() = Delete
    val DeleteSweep by lazy { icon("Clear", s("M3.5 7h10M7.5 7l.6 11c.1.8.7 1.4 1.5 1.4h1.8c.8 0 1.4-.6 1.5-1.4l.6-11M15.5 9.5h5M16.5 13.5h4M17.5 17.5h3")) }
    val RemoveCircleOutline by lazy { icon("Remove", s(circle(12f, 12f, 8.5f)), s("M8.5 12h7")) }
    val Visibility by lazy { icon("Show", s(EYE), s(circle(12f, 12f, 2.8f))) }
    val VisibilityOff by lazy { icon("Hide", s(EYE), s(circle(12f, 12f, 2.8f)), s("M4 4l16 16")) }
    val OpenInNew by lazy { icon("Open", s("M14 4.5h5.5V10M19.5 4.5 11 13M18 14v3.5a2 2 0 0 1-2 2H6.5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2H10")) }
    val FileOpen by lazy { icon("File", s("M13.5 3.5H7.5a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2h9a2 2 0 0 0 2-2V8.5ZM13.5 3.5v5h5")) }
    val ContentPaste by lazy { icon("Paste", s(rect(5f, 4.5f, 14f, 16f, 2.5f)), s(rect(9f, 2.8f, 6f, 3.4f, 1.2f))) }

    // ---- Información y ajustes ----
    val Info by lazy { icon("Info", s(circle(12f, 12f, 8.5f)), s("M12 11v5.5"), f(circle(12f, 7.9f, 1.05f))) }
    val Error by lazy { icon("Error", s(circle(12f, 12f, 8.5f)), s("M12 7.5v5.5"), f(circle(12f, 16.2f, 1.05f))) }
    val Settings by lazy {
        val spokes = (0 until 8).joinToString("") { i ->
            val a = Math.toRadians(i * 45.0 + 22.5)
            val x1 = 12 + 6.8 * cos(a); val y1 = 12 + 6.8 * sin(a)
            val x2 = 12 + 9.0 * cos(a); val y2 = 12 + 9.0 * sin(a)
            "M${n(x1.toFloat())} ${n(y1.toFloat())}L${n(x2.toFloat())} ${n(y2.toFloat())}"
        }
        icon("Settings", s(circle(12f, 12f, 6.8f)), s(circle(12f, 12f, 2.6f)), s(spokes))
    }
    val Timer by lazy { icon("Timer", s(circle(12f, 13.5f, 7.5f)), s("M12 9.5v4l2.5 1.8M9.5 2.8h5")) }
    val Bedtime by lazy { icon("Moon", s("M19.5 14.6A7.8 7.8 0 1 1 9.4 4.5a6.2 6.2 0 0 0 10.1 10.1Z")) }
    val Speed by lazy { icon("Speed", s("M4.6 17.5a8.5 8.5 0 1 1 14.8 0M12 13.5l3.8-3.8"), f(circle(12f, 13.5f, 1.3f))) }
    val NotificationsNone by lazy { icon("Bell", s("M6.5 16.5v-5a5.5 5.5 0 0 1 11 0v5l1.5 1.8H5ZM10 20.8h4")) }
    val NotificationsActive by lazy { icon("BellOn", s("M6.5 16.5v-5a5.5 5.5 0 0 1 11 0v5l1.5 1.8H5ZM10 20.8h4M3 9c.4-1.9 1.3-3.4 2.7-4.5M21 9c-.4-1.9-1.3-3.4-2.7-4.5")) }
    val WifiOff by lazy { icon("Offline", s("M2.5 9a14 14 0 0 1 19 0M5.5 12.5a9.5 9.5 0 0 1 13 0M8.8 16a4.5 4.5 0 0 1 6.4 0M4 4l16 16"), f(circle(12f, 19.3f, 1.1f))) }
    val VolumeUp by lazy { icon("VolUp", s("M4 9.8v4.4c0 .4.3.8.8.8h2.7l4.5 3.8V5.2L7.5 9H4.8c-.5 0-.8.4-.8.8ZM15.5 9a4.2 4.2 0 0 1 0 6M18.3 6.3a8 8 0 0 1 0 11.4")) }
    val VolumeDown by lazy { icon("VolDown", s("M5 9.8v4.4c0 .4.3.8.8.8h2.7l4.5 3.8V5.2L8.5 9H5.8c-.5 0-.8.4-.8.8ZM16.5 9a4.2 4.2 0 0 1 0 6")) }
}
