package com.musicdelux.player.ui.stats

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.musicdelux.player.data.Song
import com.musicdelux.player.data.YearStats
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.components.ArtistImage
import com.musicdelux.player.ui.components.ArtworkImage
import com.musicdelux.player.ui.components.EmptyState
import com.musicdelux.player.ui.components.LocalActions
import com.musicdelux.player.ui.components.SimpleTopBar
import com.musicdelux.player.ui.theme.Md
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.sin

private val MONTHS = listOf("E", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D")
private val MONTHS_LONG = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
private val DAYS = listOf("", "domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")

/** Colores de cada historia: fondo, forma decorativa y tinta (texto). */
private data class Look(val bg: Color, val shape: Color, val ink: Color, val deco: Deco)
private enum class Deco { CIRCLES, STRIPES, BLOB, SQUARES, WAVES, RINGS, BURST }

private val Lime = Color(0xFFCDF564)
private val Pink = Color(0xFFFF5AA5)
private val Violet = Color(0xFF5B2BE0)
private val Orange = Color(0xFFFF6B2C)
private val Navy = Color(0xFF101A4A)
private val Mint = Color(0xFF2DE2A6)
private val Sun = Color(0xFFFFD23F)
private val Ink = Color(0xFF111111)
private val Red = Color(0xFFE8173F)
private val Sky = Color(0xFF4FB3FF)

private class Story(val look: Look, val content: @Composable ColumnScope.(active: Boolean) -> Unit)

/**
 * "Tu año en música": historias a pantalla completa (toca a la derecha para avanzar, a la
 * izquierda para volver, mantén pulsado para pausar). El tiempo es el que de verdad sonó.
 */
@Composable
fun WrappedScreen() {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var year by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.YEAR)) }
    var stats by remember { mutableStateOf<YearStats?>(null) }
    LaunchedEffect(year) { stats = null; stats = c.repository.yearInMusic(year) }

    val st = stats
    if (st == null || st.isEmpty) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            SimpleTopBar("Tu año en música", onBack = actions.back)
            if (st != null) {
                YearChips(st, year, Color.White) { year = it }
                EmptyState(Md.Headphones, "Aún no hay datos de $year", "Escucha música y vuelve aquí: tu resumen se arma solo, sin conexión.")
            }
        }
        return
    }

    val stories = remember(st) { buildStories(st) { year = it } }
    var index by remember(st) { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    val progress = remember(st) { Animatable(0f) }
    val layer = rememberGraphicsLayer()

    // Avance automático: cada historia dura 8 s (la última se queda).
    LaunchedEffect(index, paused, st) {
        if (paused) return@LaunchedEffect
        if (index == stories.lastIndex) { progress.snapTo(1f); return@LaunchedEffect }
        val left = ((1f - progress.value) * 8000).toInt()
        progress.animateTo(1f, tween(left, easing = LinearEasing))
        index++
        progress.snapTo(0f)
    }
    fun go(to: Int) {
        val t = to.coerceIn(0, stories.lastIndex)
        scope.launch { progress.snapTo(0f) }
        index = t
    }

    val story = stories[index]
    Box(Modifier.fillMaxSize().background(story.look.bg)) {
        // Lo que se captura al compartir: fondo, formas y textos de la historia.
        Box(
            Modifier.fillMaxSize()
                .drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }
                .background(story.look.bg)
                .pointerInput(stories) {
                    detectTapGestures(
                        onPress = {
                            paused = true
                            tryAwaitRelease()
                            paused = false
                        },
                        onTap = { pos -> if (pos.x < size.width / 3f) go(index - 1) else go(index + 1) },
                    )
                },
        ) {
            Decoration(story.look, index)
            AnimatedContent(
                targetState = index,
                transitionSpec = { (fadeIn(tween(350)) + scaleIn(tween(450), initialScale = 0.94f)) togetherWith fadeOut(tween(200)) },
                label = "story",
            ) { i ->
                val s = stories[i]
                Column(
                    Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                        .padding(start = 26.dp, end = 26.dp, top = 64.dp, bottom = 84.dp),
                ) { s.content(this, i == index) }
            }
            Text(
                "MUSIC DELUX · ${st.year}",
                Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 26.dp, bottom = 28.dp),
                color = story.look.ink.copy(alpha = 0.6f), fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold,
            )
        }

        // Barras de progreso y controles (no salen en la imagen compartida).
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                stories.indices.forEach { i ->
                    val f = when {
                        i < index -> 1f
                        i == index -> progress.value
                        else -> 0f
                    }
                    Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(50)).background(story.look.ink.copy(alpha = 0.25f))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(story.look.ink))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = actions.back) { Icon(Md.Close, "Cerrar", tint = story.look.ink) }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = {
                    scope.launch {
                        val bmp = layer.toImageBitmap().asAndroidBitmap()
                        shareImage(context, bmp, "music_delux_${st.year}_${index + 1}.png")
                    }
                }) { Icon(Md.OpenInNew, "Compartir", tint = story.look.ink) }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------
// Historias
// ------------------------------------------------------------------------------------------

private fun buildStories(st: YearStats, onYear: (Int) -> Unit): List<Story> = buildList {
    val minutes = st.minutes
    val hours = minutes / 60
    val topSong = st.topSongs.firstOrNull()
    val topArtist = st.topArtists.firstOrNull()

    // 1 · Portada
    add(Story(Look(Violet, Lime, Color.White, Deco.BURST)) { active ->
        YearChips(st, st.year, Color.White, onYear)
        Spacer(Modifier.weight(1f))
        Pop(active, 0) { Big("Tu", Color.White, 64) }
        Pop(active, 1) { Big("${st.year}", Lime, 96) }
        Pop(active, 2) { Big("en música", Color.White, 48) }
        Spacer(Modifier.height(20.dp))
        Pop(active, 3) { Body("Un año entero de canciones, repeticiones y momentos. Veamos qué sonó en tu vida.", Color.White) }
        Spacer(Modifier.weight(1f))
        Body("Toca para continuar →", Color.White.copy(alpha = 0.7f), 13)
    })

    // 2 · Minutos reales
    add(Story(Look(Lime, Violet, Ink, Deco.CIRCLES)) { active ->
        Spacer(Modifier.weight(1f))
        Pop(active, 0) { Body("Este año escuchaste", Ink, 22) }
        CountUp(minutes, active, Ink, 84)
        Pop(active, 1) { Big("minutos", Violet, 40) }
        Spacer(Modifier.height(22.dp))
        Pop(active, 2) {
            Body(
                when {
                    hours >= 24 * 7 -> "Eso son ${hours / 24} días enteros con música. Una semana o más sin parar."
                    hours >= 24 -> "Eso es más de ${hours / 24} ${if (hours / 24 == 1L) "día" else "días"} completos sonando sin parar."
                    hours >= 2 -> "Eso son ${hours} horas: como ver ${hours / 2} películas seguidas."
                    else -> "Apenas empieza tu historia. Lo mejor está por sonar."
                },
                Ink,
            )
        }
        Spacer(Modifier.height(10.dp))
        Pop(active, 3) {
            Body(
                if (st.realTimeShare >= 0.95f) "Contado segundo a segundo: solo el tiempo que de verdad sonó."
                else "Medido segundo a segundo desde v0.9.0 (lo anterior se estimó con la duración).",
                Ink.copy(alpha = 0.6f), 13,
            )
        }
        Spacer(Modifier.weight(1f))
    })

    // 3 · Cifras
    add(Story(Look(Navy, Pink, Color.White, Deco.SQUARES)) { active ->
        Pop(active, 0) { Big("Tu año en cifras", Color.White, 40) }
        Spacer(Modifier.height(26.dp))
        Stat(active, 1, "%,d".format(st.plays), "reproducciones", Pink)
        Stat(active, 2, "%,d".format(st.distinctSongs), "canciones distintas", Sun)
        Stat(active, 3, "%,d".format(st.distinctArtists), "artistas", Mint)
        Stat(active, 4, "${st.activeDays}", if (st.activeDays == 1) "día con música" else "días con música", Sky)
        Spacer(Modifier.weight(1f))
        Pop(active, 5) {
            Body(
                if (st.distinctSongs > st.plays / 2) "Te gusta descubrir: casi nunca repites dos veces lo mismo."
                else "Sabes lo que te gusta y lo pones una y otra vez.",
                Color.White.copy(alpha = 0.85f),
            )
        }
    })

    // 4 · Género
    if (st.topGenres.isNotEmpty()) add(Story(Look(Orange, Sun, Ink, Deco.WAVES)) { active ->
        Pop(active, 0) { Body("Tu sonido del año fue", Ink, 22) }
        Spacer(Modifier.height(6.dp))
        Pop(active, 1) { Big(st.topGenres.first().first, Color.White, 56) }
        Spacer(Modifier.height(26.dp))
        val max = st.topGenres.first().second.toFloat()
        st.topGenres.forEachIndexed { i, (g, n) ->
            Pop(active, i + 2) {
                Column(Modifier.padding(vertical = 6.dp)) {
                    Text("${i + 1}. $g", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    GrowBar(active, n / max, if (i == 0) Color.White else Ink.copy(alpha = 0.75f))
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Pop(active, 8) { Body(genrePhrase(st.topGenres.first().first), Ink) }
    })

    // 5 · Artista del año
    if (topArtist != null) add(Story(Look(Pink, Navy, Color.White, Deco.RINGS)) { active ->
        val (name, plays, cover) = topArtist
        Pop(active, 0) { Body("Tu artista del año", Color.White, 22) }
        Spacer(Modifier.height(20.dp))
        Pop(active, 1) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                ArtistImage(name, cover, Modifier.fillMaxWidth(0.72f).aspectRatio(1f), CircleShape)
            }
        }
        Spacer(Modifier.height(20.dp))
        Pop(active, 2) { Big(name, Color.White, 44) }
        Pop(active, 3) { Body("${st.artistMinutes[name] ?: 0} minutos juntos · $plays reproducciones", Navy, 17) }
        Spacer(Modifier.weight(1f))
        Pop(active, 4) { Body("No es casualidad: estuvo contigo en los mejores momentos del año.", Color.White) }
    })

    // 6 · Top 5 artistas
    if (st.topArtists.size > 1) add(Story(Look(Ink, Lime, Color.White, Deco.STRIPES)) { active ->
        Pop(active, 0) { Big("Tus artistas top", Lime, 40) }
        Spacer(Modifier.height(22.dp))
        st.topArtists.forEachIndexed { i, (name, _, cover) ->
            Pop(active, i + 1) {
                Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", color = if (i == 0) Lime else Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(40.dp))
                    ArtistImage(name, cover, Modifier.size(if (i == 0) 64.dp else 52.dp), CircleShape)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, color = Color.White, fontSize = if (i == 0) 21.sp else 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${st.artistMinutes[name] ?: 0} min", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
                    }
                }
            }
        }
    })

    // 7 · Canción del año
    if (topSong != null) add(Story(Look(Mint, Violet, Ink, Deco.BLOB)) { active ->
        val (song, plays) = topSong
        Pop(active, 0) { Body("La canción que más sonó", Ink, 22) }
        Spacer(Modifier.height(20.dp))
        Pop(active, 1) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Spinning(active) { ArtworkImage(song, Modifier.fillMaxWidth(0.74f).aspectRatio(1f), RoundedCornerShape(22.dp)) }
            }
        }
        Spacer(Modifier.height(20.dp))
        Pop(active, 2) { Big(song.title, Ink, 38) }
        Pop(active, 3) { Body(song.displayArtist, Violet, 18) }
        Spacer(Modifier.height(10.dp))
        Pop(active, 4) { Body("La pusiste $plays veces: ${st.songMinutes[song.id] ?: 0} minutos de puro replay.", Ink) }
        Spacer(Modifier.weight(1f))
    })

    // 8 · Top 5 canciones
    if (st.topSongs.size > 1) add(Story(Look(Sun, Red, Ink, Deco.SQUARES)) { active ->
        Pop(active, 0) { Big("Tus canciones top", Ink, 40) }
        Spacer(Modifier.height(20.dp))
        st.topSongs.take(5).forEachIndexed { i, (s, n) ->
            Pop(active, i + 1) { SongLine(i + 1, s, "${n}× · ${st.songMinutes[s.id] ?: 0} min", Ink, if (i == 0) Red else Ink) }
        }
    })

    // 9 · Personalidad musical
    val persona = personality(st)
    add(Story(Look(Red, Sun, Color.White, Deco.BURST)) { active ->
        Spacer(Modifier.weight(1f))
        Pop(active, 0) { Body("Tu personalidad musical es…", Color.White, 22) }
        Spacer(Modifier.height(12.dp))
        Pop(active, 1) { Text(persona.emoji, fontSize = 72.sp) }
        Pop(active, 2) { Big(persona.title, Sun, 50) }
        Spacer(Modifier.height(14.dp))
        Pop(active, 3) { Body(persona.text, Color.White) }
        Spacer(Modifier.weight(1f))
    })

    // 10 · Mes a mes
    add(Story(Look(Sky, Navy, Ink, Deco.WAVES)) { active ->
        val top = st.topMonth
        Pop(active, 0) { Body("Tu mes más musical", Ink, 20) }
        Pop(active, 1) { Big(top?.let { MONTHS_LONG[it].replaceFirstChar(Char::uppercase) } ?: "—", Navy, 56) }
        top?.let { Pop(active, 2) { Body("${st.monthMinutes[it]} minutos ese mes", Ink) } }
        Spacer(Modifier.height(20.dp))
        val max = (st.monthMinutes.maxOrNull() ?: 1L).coerceAtLeast(1L).toFloat()
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
            st.monthMinutes.forEachIndexed { i, m ->
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                    val grow = remember(active) { Animatable(if (active) 0f else 1f) }
                    LaunchedEffect(active) { if (active) grow.animateTo(1f, tween(700, delayMillis = 300 + i * 60, easing = FastOutSlowInEasing)) }
                    Box(
                        Modifier.fillMaxWidth().fillMaxHeight(((m / max).coerceAtLeast(0.03f) * 0.9f * grow.value).coerceAtLeast(0.001f))
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                            .background(if (i == top) Navy else Color.White.copy(alpha = 0.7f)),
                    )
                    Text(MONTHS[i], color = Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        st.busiestDay?.let { (doy, min) ->
            val cal = Calendar.getInstance().apply { clear(); set(Calendar.YEAR, st.year); set(Calendar.DAY_OF_YEAR, doy) }
            Spacer(Modifier.height(12.dp))
            Pop(active, 3) { Body("Tu día récord: ${cal.get(Calendar.DAY_OF_MONTH)} de ${MONTHS_LONG[cal.get(Calendar.MONTH)]}, con $min minutos.", Ink, 14) }
        }
    })

    // 11 · Hábitos
    add(Story(Look(Navy, Mint, Color.White, Deco.RINGS)) { active ->
        Pop(active, 0) { Big("Tus hábitos", Mint, 44) }
        Spacer(Modifier.height(14.dp))
        st.topHour?.let { h ->
            Pop(active, 1) { HourClock(st.hourCounts, h, active) }
            Pop(active, 2) { Fact("Tu hora favorita", "%02d:00 – %02d:00 · ${hourPhrase(h)}".format(h, (h + 1) % 24)) }
        }
        st.topWeekday?.let { Pop(active, 3) { Fact("Tu día favorito", "Los ${DAYS[it]}") } }
        Pop(active, 4) { Fact("Racha más larga", "${st.longestStreak} ${if (st.longestStreak == 1) "día" else "días"} seguidos") }
        if (st.skips > 0) Pop(active, 5) { Fact("Canciones saltadas", "${st.skips} (antes de 30 s)") }
        st.firstSong?.let { Pop(active, 6) { Fact("Así empezó tu año", "${it.title} — ${it.displayArtist}") } }
    })

    // 12 · Resumen para compartir
    add(Story(Look(Violet, Pink, Color.White, Deco.CIRCLES)) { active ->
        Pop(active, 0) { Big("Mi ${st.year}", Lime, 48) }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Label("ARTISTAS TOP", Lime)
                st.topArtists.take(5).forEachIndexed { i, (n, _, _) -> Pop(active, i + 1) { Line("${i + 1}  $n") } }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Label("CANCIONES TOP", Lime)
                st.topSongs.take(5).forEachIndexed { i, (s, _) -> Pop(active, i + 1) { Line("${i + 1}  ${s.title}") } }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Label("MINUTOS", Lime)
                Text("%,d".format(minutes), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black)
            }
            Column(Modifier.weight(1f)) {
                Label("GÉNERO TOP", Lime)
                Text(st.topGenres.firstOrNull()?.first ?: "—", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(16.dp))
        Label("PERSONALIDAD", Lime)
        Text("${persona.emoji} ${persona.title}", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.weight(1f))
        Body("Toca el botón de compartir arriba para presumirlo ↗", Color.White.copy(alpha = 0.7f), 13)
    })
}

// ------------------------------------------------------------------------------------------
// Frases
// ------------------------------------------------------------------------------------------

private data class Persona(val emoji: String, val title: String, val text: String)

private fun personality(st: YearStats): Persona {
    val total = st.hourCounts.sum().coerceAtLeast(1).toFloat()
    val night = (st.hourCounts.slice(22..23).sum() + st.hourCounts.slice(0..4).sum()) / total
    val morning = st.hourCounts.slice(5..9).sum() / total
    val loyalty = (st.topSongs.firstOrNull()?.second ?: 0) / st.plays.coerceAtLeast(1).toFloat()
    val variety = st.distinctSongs / st.plays.coerceAtLeast(1).toFloat()
    return when {
        night > 0.35f -> Persona("🦉", "Búho nocturno", "Cuando todos duermen, tú subes el volumen. Tus mejores canciones suenan de madrugada.")
        morning > 0.3f -> Persona("🌅", "Alma madrugadora", "Empiezas el día con banda sonora. El café sabe mejor con tu música.")
        loyalty > 0.12f -> Persona("💘", "Fiel hasta el final", "Cuando una canción te atrapa, no la sueltas. Repetir también es un arte.")
        st.longestStreak >= 30 -> Persona("🏃", "Maratonista", "${st.longestStreak} días seguidos con música. Tu constancia no tiene pausa.")
        variety > 0.6f -> Persona("🧭", "Explorador sonoro", "Siempre buscando algo nuevo: tu biblioteca es un mapa sin terminar.")
        st.distinctArtists >= 50 -> Persona("🎛️", "Coleccionista", "Más de ${st.distinctArtists} artistas distintos. Tu gusto no cabe en una sola etiqueta.")
        else -> Persona("🎧", "Melómano total", "La música no es tu fondo: es la protagonista de tus días.")
    }
}

private fun genrePhrase(genre: String): String {
    val g = genre.lowercase()
    return when {
        "rock" in g || "metal" in g -> "Guitarras al frente y volumen al máximo. Así suena tu año."
        "pop" in g -> "Coros pegajosos y estribillos en repeat. Tu año fue puro brillo."
        "reggaeton" in g || "urbano" in g || "latin" in g -> "Perreo, ritmo y cero excusas para quedarse quieto."
        "hip" in g || "rap" in g || "trap" in g -> "Barras, beats y flow. Tu año habló en rimas."
        "electr" in g || "house" in g || "techno" in g || "dance" in g -> "Tu año tuvo BPM altos y la pista siempre encendida."
        "jazz" in g || "blues" in g -> "Notas libres y alma vieja. Tu año tuvo clase."
        "clás" in g || "clas" in g -> "Orquestas en tu bolsillo. Elegancia pura."
        "regional" in g || "banda" in g || "ranchera" in g || "corrido" in g -> "Con sentimiento y a todo pulmón, como se debe."
        else -> "Tu sello personal: nadie suena como tú."
    }
}

private fun hourPhrase(h: Int) = when (h) {
    in 5..8 -> "madrugador"
    in 9..12 -> "de mañana"
    in 13..16 -> "de tarde"
    in 17..20 -> "al caer el sol"
    in 21..23 -> "de noche"
    else -> "de madrugada"
}

// ------------------------------------------------------------------------------------------
// Piezas visuales
// ------------------------------------------------------------------------------------------

/** Formas de fondo animadas (cambian con cada historia). */
@Composable
private fun BoxScope.Decoration(look: Look, seed: Int) {
    val t = rememberInfiniteTransition(label = "deco")
    val turn by t.animateFloat(0f, 360f, infiniteRepeatable(tween(24_000, easing = LinearEasing)), label = "turn")
    val breathe by t.animateFloat(0.92f, 1.08f, infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathe")
    val color = look.shape
    Canvas(Modifier.matchParentSize()) {
        val w = size.width
        val h = size.height
        when (look.deco) {
            Deco.CIRCLES -> {
                drawCircle(color, w * 0.55f * breathe, Offset(w * 1.05f, h * 0.12f))
                drawCircle(color.copy(alpha = 0.55f), w * 0.32f, Offset(-w * 0.05f, h * 0.92f))
                drawCircle(color.copy(alpha = 0.35f), w * 0.12f * breathe, Offset(w * 0.8f, h * 0.78f))
            }
            Deco.STRIPES -> rotate(-20f + seed * 3, Offset(w / 2, h / 2)) {
                for (i in -6..12) {
                    drawRect(color.copy(alpha = if (i % 3 == 0) 0.9f else 0.18f), Offset(-w, i * h / 10f + turn / 360f * h / 10f), Size(w * 3, h / 34f))
                }
            }
            Deco.BLOB -> {
                val path = Path()
                val cx = w * 0.85f; val cy = h * 0.2f; val r = w * 0.5f
                for (k in 0..64) {
                    val a = k / 64f * 2 * PI
                    val rr = r * (1 + 0.12f * sin(a * 4 + turn / 57.3).toFloat())
                    val x = cx + rr * kotlin.math.cos(a).toFloat(); val y = cy + rr * sin(a).toFloat()
                    if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                drawPath(path, color)
                drawCircle(color.copy(alpha = 0.4f), w * 0.22f * breathe, Offset(w * 0.1f, h * 0.85f))
            }
            Deco.SQUARES -> {
                rotate(turn, Offset(w * 0.9f, h * 0.15f)) {
                    drawRoundRect(color, Offset(w * 0.9f - w * 0.25f, h * 0.15f - w * 0.25f), Size(w * 0.5f, w * 0.5f), CornerRadius(40f))
                }
                rotate(-turn * 0.7f, Offset(w * 0.1f, h * 0.88f)) {
                    drawRoundRect(color.copy(alpha = 0.5f), Offset(w * 0.1f - w * 0.15f, h * 0.88f - w * 0.15f), Size(w * 0.3f, w * 0.3f), CornerRadius(24f))
                }
            }
            Deco.WAVES -> {
                for (row in 0..4) {
                    val path = Path()
                    val base = h * (0.62f + row * 0.09f)
                    path.moveTo(0f, base)
                    var x = 0f
                    while (x <= w) {
                        path.lineTo(x, base + 22f * sin((x / w * 4 * PI) + turn / 57.3 + row).toFloat())
                        x += 8f
                    }
                    drawPath(path, color.copy(alpha = 0.35f + row * 0.12f), style = Stroke(14f, cap = StrokeCap.Round))
                }
            }
            Deco.RINGS -> {
                for (k in 1..6) drawCircle(color.copy(alpha = 0.10f + k * 0.07f), w * 0.12f * k * breathe, Offset(w * 0.5f, h * 1.02f), style = Stroke(10f))
            }
            Deco.BURST -> rotate(turn, Offset(w * 0.5f, h * 0.5f)) {
                for (k in 0 until 16) {
                    rotate(k * 22.5f, Offset(w * 0.5f, h * 0.5f)) {
                        drawRect(color.copy(alpha = if (k % 2 == 0) 0.35f else 0.15f), Offset(w * 0.5f, h * 0.5f - 18f), Size(h, 36f))
                    }
                }
                drawCircle(color, w * 0.18f * breathe, Offset(w * 0.5f, h * 0.5f))
            }
        }
    }
}

/** Entrada escalonada: cada pieza aparece un poco después de la anterior. */
@Composable
private fun Pop(active: Boolean, order: Int, content: @Composable () -> Unit) {
    val a = remember(active) { Animatable(if (active) 0f else 1f) }
    LaunchedEffect(active) { if (active) a.animateTo(1f, tween(500, delayMillis = 150 + order * 140, easing = FastOutSlowInEasing)) }
    Box(
        Modifier.graphicsLayer {
            alpha = a.value
            translationY = 24.dp.toPx() * (1 - a.value)
            scaleX = 0.96f + 0.04f * a.value
            scaleY = scaleX
        },
    ) { content() }
}

@Composable
private fun CountUp(target: Long, active: Boolean, color: Color, size: Int) {
    val a = remember(active, target) { Animatable(if (active) 0f else target.toFloat()) }
    LaunchedEffect(active, target) { if (active) a.animateTo(target.toFloat(), tween(1800, delayMillis = 250, easing = FastOutSlowInEasing)) }
    Text("%,d".format(a.value.toLong()), color = color, fontSize = size.sp, fontWeight = FontWeight.Black, lineHeight = (size * 1.02f).sp)
}

@Composable
private fun Spinning(active: Boolean, content: @Composable () -> Unit) {
    val t = rememberInfiniteTransition(label = "wobble")
    val r by t.animateFloat(-3f, 3f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "r")
    Box(Modifier.rotate(if (active) r else 0f)) { content() }
}

@Composable
private fun GrowBar(active: Boolean, fraction: Float, color: Color) {
    val a = remember(active) { Animatable(if (active) 0f else 1f) }
    LaunchedEffect(active) { if (active) a.animateTo(1f, tween(900, delayMillis = 400, easing = FastOutSlowInEasing)) }
    Box(
        Modifier.padding(top = 4.dp).fillMaxWidth((fraction * a.value).coerceIn(0.02f, 1f)).height(14.dp)
            .clip(RoundedCornerShape(50)).background(color),
    )
}

/** Reloj de 24 horas con una barra por hora; la favorita resaltada. */
@Composable
private fun HourClock(counts: List<Int>, top: Int, active: Boolean) {
    val a = remember(active) { Animatable(if (active) 0f else 1f) }
    LaunchedEffect(active) { if (active) a.animateTo(1f, tween(1000, delayMillis = 300)) }
    val max = (counts.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val c = Offset(size.width / 2, size.height / 2)
        val inner = size.height * 0.18f
        val outer = size.height * 0.48f
        for (h in 0 until 24) {
            val len = (outer - inner) * (counts[h] / max).coerceAtLeast(0.05f) * a.value
            rotate(h * 15f - 90f, c) {
                drawLine(
                    if (h == top) Mint else Color.White.copy(alpha = 0.35f),
                    Offset(c.x + inner, c.y), Offset(c.x + inner + len, c.y), strokeWidth = 12f, cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
private fun YearChips(st: YearStats, year: Int, ink: Color, onYear: (Int) -> Unit) {
    if (st.availableYears.size <= 1) return
    LazyRow(contentPadding = PaddingValues(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(st.availableYears.reversed()) { y ->
            val sel = y == year
            Text(
                "$y",
                Modifier.clip(RoundedCornerShape(50)).background(if (sel) ink else ink.copy(alpha = 0.18f))
                    .clickable { onYear(y) }.padding(horizontal = 16.dp, vertical = 7.dp),
                color = if (sel) Ink else ink, fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun Big(text: String, color: Color, size: Int) {
    Text(
        text, color = color, fontSize = size.sp, fontWeight = FontWeight.Black, lineHeight = (size * 1.02f).sp,
        maxLines = 3, overflow = TextOverflow.Ellipsis, letterSpacing = (-1).sp,
    )
}

@Composable
private fun Body(text: String, color: Color, size: Int = 17) {
    Text(text, color = color, fontSize = size.sp, fontWeight = FontWeight.SemiBold, lineHeight = (size * 1.35f).sp)
}

@Composable
private fun Label(text: String, color: Color) {
    Text(text, color = color, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(bottom = 4.dp))
}

@Composable
private fun Line(text: String) {
    Text(text, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 2.dp))
}

@Composable
private fun Stat(active: Boolean, order: Int, value: String, label: String, color: Color) {
    Pop(active, order) {
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.Bottom) {
            Text(value, color = color, fontSize = 44.sp, fontWeight = FontWeight.Black, lineHeight = 46.sp)
            Spacer(Modifier.width(10.dp))
            Text(label, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(label, color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp)
        Text(value, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SongLine(rank: Int, s: Song, sub: String, ink: Color, rankColor: Color) {
    Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$rank", color = rankColor, fontSize = 28.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(38.dp))
        ArtworkImage(s, Modifier.size(54.dp), RoundedCornerShape(10.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.title, color = ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${s.displayArtist} · $sub", color = ink.copy(alpha = 0.7f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Comparte una imagen generada por la app (vía FileProvider, sin Internet). */
suspend fun shareImage(context: Context, bmp: Bitmap, name: String) {
    val file = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        File(dir, name).also { f -> f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Compartir").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Suppress("unused")
private val unusedTextAlign = TextAlign.Center
