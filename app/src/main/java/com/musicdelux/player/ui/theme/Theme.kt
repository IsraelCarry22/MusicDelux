package com.musicdelux.player.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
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

/** Un tema sólido: fondo, superficies y colores de texto que combinan entre sí. */
data class AppTheme(
    val key: String,
    val name: String,
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val text: Color,
    val textSecondary: Color,
    val light: Boolean,
)

/** Temas a elegir en Ajustes → Apariencia. En los claros el texto pasa a ser oscuro automáticamente. */
private fun currentHour() = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)

/** ¿Es "de día" a esta hora? Admite horarios que cruzan la medianoche. */
fun isDay(hour: Int, start: Int, end: Int) = if (start <= end) hour in start until end else hour >= start || hour < end

object AppThemes {
    private fun dark(key: String, name: String, bg: Long, surface: Long, high: Long, secondary: Long = 0xFFB3B3BB) =
        AppTheme(key, name, Color(bg), Color(surface), Color(high), Color.White, Color(secondary), light = false)
    private fun light(key: String, name: String, bg: Long, surface: Long, high: Long, text: Long, secondary: Long) =
        AppTheme(key, name, Color(bg), Color(surface), Color(high), Color(text), Color(secondary), light = true)

    val list = listOf(
        dark("dark", "Oscuro", 0xFF0F0F10, 0xFF1B1B1E, 0xFF26262B),
        dark("amoled", "Negro puro", 0xFF000000, 0xFF0C0C0D, 0xFF19191C),
        dark("slate", "Pizarra", 0xFF161B22, 0xFF1F2630, 0xFF2A3340, 0xFFAEB8C6),
        dark("navy", "Azul noche", 0xFF0B1426, 0xFF14203A, 0xFF1E2C4D, 0xFFA9B6D3),
        dark("forest", "Bosque", 0xFF0D1712, 0xFF16241C, 0xFF203328, 0xFFA8BFB0),
        dark("wine", "Vino", 0xFF1A0B12, 0xFF28131C, 0xFF371B27, 0xFFC7A9B5),
        dark("coffee", "Café", 0xFF19130F, 0xFF261D17, 0xFF342820, 0xFFC4B3A5),
        light("light", "Claro", 0xFFF6F6F8, 0xFFFFFFFF, 0xFFE9E9EE, 0xFF141417, 0xFF5F5F6B),
        light("sand", "Arena", 0xFFF4EDE1, 0xFFFBF6EE, 0xFFE8DECD, 0xFF2A2118, 0xFF6E6152),
        light("mint", "Menta", 0xFFE7F4EE, 0xFFF4FBF7, 0xFFD5EADF, 0xFF13261D, 0xFF4E6A5C),
        light("sky", "Cielo", 0xFFE8F0FB, 0xFFF5F9FF, 0xFFD6E3F5, 0xFF111C2E, 0xFF52617A),
        light("lavender", "Lavanda", 0xFFEEE9FA, 0xFFF8F5FF, 0xFFDFD6F3, 0xFF1D1530, 0xFF62577D),
        light("rose", "Rosa", 0xFFFBEAEE, 0xFFFFF6F8, 0xFFF1D6DD, 0xFF2D1219, 0xFF7A5560),
    )
    fun of(key: String) = list.firstOrNull { it.key == key } ?: list.first()
}

/** Paleta de la app. El acento, los fondos y los textos cambian según el tema (y la portada, en modo automático). */
object Palette {
    var Background by mutableStateOf(Color(0xFF0F0F10)); internal set
    var Surface by mutableStateOf(Color(0xFF1B1B1E)); internal set
    var SurfaceHigh by mutableStateOf(Color(0xFF26262B)); internal set
    var Accent by mutableStateOf(Color(0xFFFF6A2B)); internal set
    val AccentDeep: Color get() = lerp(Accent, Color(0xFF8A0F2A), 0.35f)
    var TextPrimary by mutableStateOf(Color(0xFFFFFFFF)); internal set
    var TextSecondary by mutableStateOf(Color(0xFFB3B3BB)); internal set
    /** true en temas claros (texto oscuro, iconos de la barra de estado oscuros). */
    var IsLight by mutableStateOf(false); internal set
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
private fun typography(secondary: Color) = Typography(
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    bodyMedium = base.bodyMedium.copy(color = secondary),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
)

@Composable
fun MusicDeluxTheme(content: @Composable () -> Unit) {
    val c = MusicApp.instance.container
    val accentKey by c.prefs.accent.collectAsStateWithLifecycle()
    val fixedKey by c.prefs.theme.collectAsStateWithLifecycle()
    val mode by c.prefs.themeMode.collectAsStateWithLifecycle()
    val lightKey by c.prefs.themeLight.collectAsStateWithLifecycle()
    val darkKey by c.prefs.themeDark.collectAsStateWithLifecycle()
    val dayStart by c.prefs.dayStart.collectAsStateWithLifecycle()
    val dayEnd by c.prefs.dayEnd.collectAsStateWithLifecycle()
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    // Hora actual, revisada cada minuto (solo en el modo "por hora").
    var hour by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(currentHour()) }
    androidx.compose.runtime.LaunchedEffect(mode) {
        while (mode == "schedule") { hour = currentHour(); kotlinx.coroutines.delay(60_000) }
    }
    val themeKey = when (mode) {
        "system" -> if (systemDark) darkKey else lightKey
        "schedule" -> if (isDay(hour, dayStart, dayEnd)) lightKey else darkKey
        else -> fixedKey
    }
    val theme = AppThemes.of(themeKey)
    val song by c.player.currentSong.collectAsStateWithLifecycle()
    val artColor by rememberArtworkColor(if (accentKey == "auto") song else null)

    val accentTarget = if (accentKey == "auto") (if (song != null) vivid(artColor) else AccentOptions.of("orange")) else AccentOptions.of(accentKey)
    val accent by animateColorAsState(accentTarget, tween(500), label = "accent")
    val anim = tween<Color>(400)
    val bg by animateColorAsState(theme.background, anim, label = "bg")
    val surface by animateColorAsState(theme.surface, anim, label = "surface")
    val surfaceHigh by animateColorAsState(theme.surfaceHigh, anim, label = "surfaceHigh")
    val text by animateColorAsState(theme.text, anim, label = "text")
    val textSecondary by animateColorAsState(theme.textSecondary, anim, label = "text2")
    // Se asignan durante la composición para que todo lo que se dibuja en este frame use el tema nuevo.
    Palette.Accent = accent
    Palette.Background = bg
    Palette.Surface = surface
    Palette.SurfaceHigh = surfaceHigh
    Palette.TextPrimary = text
    Palette.TextSecondary = textSecondary
    Palette.IsLight = theme.light

    // Iconos de la barra de estado y de navegación oscuros en temas claros.
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = theme.light
            isAppearanceLightNavigationBars = theme.light
        }
    }

    val outline = if (theme.light) text.copy(alpha = 0.18f) else Color(0xFF3A3A40)
    val scheme = if (theme.light) lightColorScheme(
        primary = accent, onPrimary = Color.White, secondary = Palette.AccentDeep,
        background = bg, onBackground = text, surface = surface, onSurface = text,
        surfaceVariant = surfaceHigh, onSurfaceVariant = textSecondary,
        surfaceContainer = surface, surfaceContainerHigh = surfaceHigh, surfaceContainerLow = surface,
        surfaceContainerHighest = surfaceHigh, outline = outline,
    ) else darkColorScheme(
        primary = accent, onPrimary = Color.White, secondary = Palette.AccentDeep,
        background = bg, onBackground = text, surface = surface, onSurface = text,
        surfaceVariant = surfaceHigh, onSurfaceVariant = textSecondary,
        surfaceContainer = surface, surfaceContainerHigh = surfaceHigh, surfaceContainerLow = surface,
        outline = outline,
    )
    MaterialTheme(colorScheme = scheme, typography = typography(textSecondary)) {
        // Sin esto, los textos e iconos fuera de un Surface se dibujaban en negro.
        CompositionLocalProvider(LocalContentColor provides text, content = content)
    }
}
