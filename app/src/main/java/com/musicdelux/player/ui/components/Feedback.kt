package com.musicdelux.player.ui.components

import com.musicdelux.player.ui.theme.Md
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.musicdelux.player.ui.theme.Palette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

@Stable
class FeedbackState {
    var current by mutableStateOf<Pair<String, ImageVector>?>(null)
        private set
    var key by mutableStateOf(0)
        private set

    fun show(text: String, icon: ImageVector) {
        current = text to icon
        key++
    }

    fun hide() {
        current = null
    }
}

/** Píldora flotante que aparece desde abajo con un pequeño "pop" del icono. */
@Composable
fun FeedbackHost(state: FeedbackState, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf<Pair<String, ImageVector>?>(null) }
    val pop = remember { Animatable(1f) }
    LaunchedEffect(state.key) {
        val c = state.current ?: return@LaunchedEffect
        shown = c
        visible = true
        launch {
            pop.snapTo(0.4f)
            pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMediumLow))
        }
        delay(1900)
        visible = false
        state.hide()
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically(tween(260, easing = LinearOutSlowInEasing)) { it } + fadeIn() + scaleIn(initialScale = 0.9f),
        exit = slideOutVertically(tween(220)) { it / 2 } + fadeOut(),
    ) {
        val (text, icon) = shown ?: return@AnimatedVisibility
        Row(
            Modifier
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .shadow(12.dp, RoundedCornerShape(50))
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF2B2B31))
                .padding(start = 8.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(30.dp).scale(pop.value).clip(CircleShape).background(Palette.AccentGradient), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(text, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Corazón de favorito con rebote y destello de partículas al marcarlo. */
@Composable
fun AnimatedHeart(
    isFavorite: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    inactiveTint: Color = Color.White,
) {
    val scale = remember { Animatable(1f) }
    val burst = remember { Animatable(1f) }
    var lastFav by remember { mutableStateOf(isFavorite) }
    LaunchedEffect(isFavorite) {
        if (isFavorite && !lastFav) {
            launch {
                scale.snapTo(0.6f)
                scale.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium))
            }
            launch { burst.snapTo(0f); burst.animateTo(1f, tween(520)) }
        } else if (!isFavorite && lastFav) {
            scale.snapTo(0.85f)
            scale.animateTo(1f, tween(160))
        }
        lastFav = isFavorite
    }
    val heartColor = Color(0xFFFF3B4E)
    IconButton(onClick = onToggle, modifier = modifier) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(40.dp)) {
                val p = burst.value
                if (p < 1f) {
                    val r = this.size.minDimension / 2
                    drawCircle(heartColor.copy(alpha = (1 - p) * 0.6f), radius = r * (0.35f + 0.55f * p), style = Stroke(width = 3.dp.toPx() * (1 - p)))
                    for (i in 0 until 8) {
                        val a = Math.toRadians(i * 45.0 + 22.5)
                        val d = r * (0.4f + 0.6f * p)
                        drawCircle(
                            (if (i % 2 == 0) heartColor else Palette.Accent).copy(alpha = 1 - p),
                            radius = 2.5.dp.toPx() * (1 - p * 0.6f),
                            center = center + Offset((cos(a) * d).toFloat(), (sin(a) * d).toFloat()),
                        )
                    }
                }
            }
            Icon(
                if (isFavorite) Md.Favorite else Md.FavoriteBorder,
                if (isFavorite) "Quitar de favoritos" else "Añadir a favoritos",
                tint = if (isFavorite) heartColor else inactiveTint,
                modifier = Modifier.size(size).scale(scale.value),
            )
        }
    }
}
