package com.musicdelux.player.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicdelux.player.MusicApp
import com.musicdelux.player.ui.player.rememberArtworkColor

/** Colores de acento a elegir en Ajustes → Apariencia. */
object AccentOptions {
    val list = listOf(
        "orange" to Color(0xFFFF6A2B),
        "red" to Color(0xFFFF3B4E),
        "pink" to Color(0xFFFF4FA3),
        "purple" to Color(0xFFA66BFF),
        "blue" to Color(0xFF3D8BFF),
        "teal" to Color(0xFF1FC8B4),
        "green" to Color(0xFF3DDC84),
        "yellow" to Color(0xFFFFC233),
    )
    fun of(key: String) = list.firstOrNull { it.first == key }?.second ?: list.first().second
}

/** Paleta de la app. El acento y los fondos cambian según Ajustes (y la portada, en modo automático). */
object Palette {
    var Background by mutableStateOf(Color(0xFF0F0F10)); internal set
    var Surface by mutableStateOf(Color(0xFF1B1B1E)); internal set
    var SurfaceHigh by mutableStateOf(Color(0xFF26262B)); internal set
    var Accent by mutableStateOf(Color(0xFFFF6A2B)); internal set
    val AccentDeep: Color get() = lerp(Accent, Color(0xFF8A0F2A), 0.35f)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB3B3BB)
    val AccentGradient: Brush get() = Brush.linearGradient(listOf(Accent, AccentDeep))

    // Tarjetas de listas automáticas
    val Favorites = listOf(Color(0xFFB0186A), Color(0xFF7A1450))
    val RecentlyAdded = listOf(Color(0xFF138A9C), Color(0xFF0D5E73))
    val RecentlyPlayed = listOf(Color(0xFF4A4FC2), Color(0xFF30338A))
    val MostPlayed = listOf(Color(0xFFC2532D), Color(0xFF8A3418))
}

/** Hace que un color sacado de la portada sea lo bastante vivo para usarlo como acento. */
private fun vivid(c: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(c.toArgb(), hsv)
    hsv[1] = hsv[1].coerceAtLeast(0.5f)
    hsv[2] = hsv[2].coerceAtLeast(0.9f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

private val base = Typography()
private val typography = Typography(
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    bodyMedium = base.bodyMedium.copy(color = Palette.TextSecondary),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
)

@Composable
fun MusicDeluxTheme(content: @Composable () -> Unit) {
    val c = MusicApp.instance.container
    val accentKey by c.prefs.accent.collectAsStateWithLifecycle()
    val amoled by c.prefs.amoled.collectAsStateWithLifecycle()
    val song by c.player.currentSong.collectAsStateWithLifecycle()
    val artColor by rememberArtworkColor(if (accentKey == "auto") song else null)

    val accentTarget = if (accentKey == "auto") (if (song != null) vivid(artColor) else AccentOptions.of("orange")) else AccentOptions.of(accentKey)
    val accent by animateColorAsState(accentTarget, tween(500), label = "accent")
    val bg = if (amoled) Color.Black else Color(0xFF0F0F10)
    val surface = if (amoled) Color(0xFF0C0C0D) else Color(0xFF1B1B1E)
    val surfaceHigh = if (amoled) Color(0xFF19191C) else Color(0xFF26262B)
    SideEffect {
        Palette.Accent = accent
        Palette.Background = bg
        Palette.Surface = surface
        Palette.SurfaceHigh = surfaceHigh
    }

    val scheme = darkColorScheme(
        primary = accent,
        onPrimary = Color.White,
        secondary = Palette.AccentDeep,
        background = bg,
        onBackground = Palette.TextPrimary,
        surface = surface,
        onSurface = Palette.TextPrimary,
        surfaceVariant = surfaceHigh,
        onSurfaceVariant = Palette.TextSecondary,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceHigh,
        surfaceContainerLow = surface,
        outline = Color(0xFF3A3A40),
    )
    MaterialTheme(colorScheme = scheme, typography = typography) {
        // Sin esto, los textos e iconos fuera de un Surface se dibujaban en negro.
        CompositionLocalProvider(LocalContentColor provides Palette.TextPrimary, content = content)
    }
}
