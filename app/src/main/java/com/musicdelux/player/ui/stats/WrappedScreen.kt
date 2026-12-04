package com.musicdelux.player.ui.stats

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.musicdelux.player.data.YearStats
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.components.AccentButton
import com.musicdelux.player.ui.components.ArtworkImage
import com.musicdelux.player.ui.components.EmptyState
import com.musicdelux.player.ui.components.LocalActions
import com.musicdelux.player.ui.components.SimpleTopBar
import com.musicdelux.player.ui.theme.Md
import com.musicdelux.player.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar

private val MONTHS = listOf("Ene", "Feb", "Mar", "Abr", "May", "Jun", "Jul", "Ago", "Sep", "Oct", "Nov", "Dic")
private val MONTHS_LONG = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
private val DAYS = listOf("", "domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")

private val Gradients = listOf(
    listOf(Color(0xFFFF6A2B), Color(0xFF8A1538)),
    listOf(Color(0xFF6A3DE8), Color(0xFF1B1464)),
    listOf(Color(0xFF13A89E), Color(0xFF0B3D4F)),
    listOf(Color(0xFFE8367C), Color(0xFF4A0E3B)),
    listOf(Color(0xFF2E7CF6), Color(0xFF0E2350)),
    listOf(Color(0xFFF2A81D), Color(0xFF7A2E0E)),
    listOf(Color(0xFF3DDC84), Color(0xFF0F3D2A)),
)

/** "Tu año en música": resumen anual con tarjetas para compartir como imagen. */
@Composable
fun WrappedScreen() {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var year by remember { mutableStateOf(Calendar.getInstance().get(Calendar.YEAR)) }
    var stats by remember { mutableStateOf<YearStats?>(null) }
    LaunchedEffect(year) { stats = null; stats = c.repository.yearInMusic(year) }
    val layers = remember { mutableStateMapOf<Int, GraphicsLayer>() }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        SimpleTopBar("Tu año en música", onBack = actions.back)
        val st = stats
        if (st == null) return@Column
        if (st.availableYears.size > 1) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(st.availableYears.reversed()) { y ->
                    val sel = y == year
                    Text(
                        "$y",
                        Modifier.clip(RoundedCornerShape(50)).background(if (sel) Color.White else Palette.SurfaceHigh)
                            .clickable { year = y }.padding(horizontal = 16.dp, vertical = 7.dp),
                        color = if (sel) Color.Black else Palette.TextPrimary, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        if (st.isEmpty) {
            EmptyState(Md.Headphones, "Aún no hay datos de $year", "Escucha música y vuelve aquí: tu resumen se arma solo, sin conexión.")
            return@Column
        }
        val pages = cards(st)
        val pager = rememberPagerState { pages.size }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 24.dp), pageSpacing = 12.dp) { page ->
            val layer = rememberGraphicsLayer()
            layers[page] = layer
            Box(
                Modifier.fillMaxSize().padding(vertical = 12.dp)
                    .drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }
                    .clip(RoundedCornerShape(26.dp))
                    .background(Brush.linearGradient(Gradients[page % Gradients.size]))
                    .padding(24.dp)
            ) { Column(Modifier.fillMaxSize()) { pages[page]() } }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(pages.size) { i ->
                    Box(Modifier.size(if (i == pager.currentPage) 9.dp else 7.dp).clip(CircleShape)
                        .background(if (i == pager.currentPage) Color.White else Color.White.copy(alpha = 0.3f)))
                }
            }
            AccentButton("Compartir", icon = Md.OpenInNew) {
                val layer = layers[pager.currentPage] ?: return@AccentButton
                scope.launch {
                    val bmp = layer.toImageBitmap().asAndroidBitmap()
                    shareImage(context, bmp, "music_delux_${year}_${pager.currentPage + 1}.png")
                }
            }
        }
    }
}

private fun cards(st: YearStats): List<@Composable ColumnScope.() -> Unit> = buildList {
    add {
        Label("MUSIC DELUX · ${st.year}")
        Spacer(Modifier.weight(1f))
        Text("Este año escuchaste", color = Color.White.copy(alpha = 0.85f), fontSize = 20.sp)
        Text("%,d".format(st.minutes), color = Color.White, fontSize = 72.sp, fontWeight = FontWeight.Black, lineHeight = 74.sp)
        Text("minutos de música", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(18.dp))
        Text(
            "${st.plays} reproducciones · ${st.distinctSongs} canciones distintas · ${st.distinctArtists} artistas",
            color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp,
        )
        Spacer(Modifier.weight(1f))
        Text("Desliza para ver tu resumen →", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
    }
    st.topSongs.firstOrNull()?.let { (top, n) ->
        add {
            Label("TU CANCIÓN DEL AÑO")
            Spacer(Modifier.height(16.dp))
            ArtworkImage(top, Modifier.fillMaxWidth(0.62f).aspectRatio(1f).align(Alignment.CenterHorizontally), RoundedCornerShape(16.dp))
            Spacer(Modifier.height(14.dp))
            Text(top.title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${top.displayArtist} · $n veces", color = Color.White.copy(alpha = 0.8f), fontSize = 16.sp)
            Spacer(Modifier.height(12.dp))
            st.topSongs.drop(1).take(4).forEachIndexed { i, (s, count) ->
                Text("${i + 2}. ${s.title} — ${s.displayArtist} ($count)", color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    if (st.topArtists.isNotEmpty()) add {
        Label("TUS ARTISTAS")
        Spacer(Modifier.height(18.dp))
        st.topArtists.forEachIndexed { i, (name, n, cover) ->
            Row(Modifier.padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${i + 1}", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(30.dp))
                ArtworkImage(cover, Modifier.size(if (i == 0) 64.dp else 48.dp), CircleShape)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, color = Color.White, fontSize = if (i == 0) 20.sp else 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("$n reproducciones", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                }
            }
        }
    }
    if (st.topGenres.isNotEmpty()) add {
        Label("TUS GÉNEROS")
        Spacer(Modifier.height(10.dp))
        Text(st.topGenres.first().first, color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Black, lineHeight = 42.sp)
        Spacer(Modifier.height(20.dp))
        val max = st.topGenres.first().second.toFloat()
        st.topGenres.forEach { (g, n) ->
            Text(g, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Box(Modifier.padding(top = 4.dp, bottom = 10.dp).fillMaxWidth(n / max).height(10.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.85f)))
        }
    }
    add {
        Label("MES A MES")
        Spacer(Modifier.height(10.dp))
        st.topMonth?.let {
            Text("Tu mes más musical fue ${MONTHS_LONG[it]}", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
            Text("${st.monthMinutes[it]} minutos", color = Color.White.copy(alpha = 0.8f))
        }
        Spacer(Modifier.height(18.dp))
        val max = (st.monthMinutes.maxOrNull() ?: 1L).coerceAtLeast(1L).toFloat()
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
            st.monthMinutes.forEachIndexed { i, m ->
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().fillMaxHeight((m / max).coerceAtLeast(0.02f) * 0.9f).clip(RoundedCornerShape(6.dp))
                            .background(if (i == st.topMonth) Color.White else Color.White.copy(alpha = 0.45f))
                    )
                    Text(MONTHS[i].take(1), color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp)
                }
            }
        }
    }
    add {
        Label("TUS HÁBITOS")
        Spacer(Modifier.height(14.dp))
        st.topHour?.let { Fact("Hora favorita", "%02d:00 – %02d:00".format(it, (it + 1) % 24)) }
        st.topWeekday?.let { Fact("Día favorito", DAYS[it]) }
        Fact("Racha más larga", "${st.longestStreak} ${if (st.longestStreak == 1) "día" else "días"} seguidos")
        Fact("Días con música", "${st.activeDays}")
        st.firstSong?.let { Fact("Primera canción del año", "${it.title} — ${it.displayArtist}") }
        st.topAlbum?.let { (s, n) -> Fact("Álbum más escuchado", "${s.displayAlbum} ($n)") }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun Fact(label: String, value: String) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(label, color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
        Text(value, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
