package com.musicdelux.player.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicdelux.player.ui.normalized
import com.musicdelux.player.ui.theme.Palette
import kotlinx.coroutines.launch

private val LETTERS = listOf('#') + ('A'..'Z').toList()

/** Letra índice de un texto: A–Z, o '#' para números y símbolos. */
fun indexLetter(text: String): Char {
    val c = text.trim().normalized().firstOrNull()?.uppercaseChar() ?: return '#'
    return if (c in 'A'..'Z') c else if (c == 'Ñ') 'N' else '#'
}

/**
 * Construye el mapa letra → índice del primer elemento en el LazyColumn.
 * [offset] = cantidad de elementos (encabezados) antes de la lista.
 */
fun <T> letterIndex(items: List<T>, offset: Int, key: (T) -> String): Map<Char, Int> {
    val map = LinkedHashMap<Char, Int>()
    items.forEachIndexed { i, it -> map.putIfAbsent(indexLetter(key(it)), i + offset) }
    return map
}

/** Barra vertical A–Z a la derecha; arrastra o toca para saltar. */
@Composable
fun BoxScope.AlphabetScroller(state: LazyListState, index: Map<Char, Int>, modifier: Modifier = Modifier) {
    if (index.size < 2) return
    val scope = rememberCoroutineScope()
    var active by remember { mutableStateOf<Char?>(null) }
    var barHeight by remember { mutableStateOf(1f) }

    fun jump(y: Float) {
        val i = (y / barHeight * LETTERS.size).toInt().coerceIn(0, LETTERS.lastIndex)
        val letter = LETTERS[i]
        active = letter
        // Primera letra disponible igual o posterior; si no hay, la anterior más cercana.
        val target = LETTERS.drop(i).firstNotNullOfOrNull { index[it] }
            ?: LETTERS.take(i).reversed().firstNotNullOfOrNull { index[it] } ?: return
        scope.launch { state.scrollToItem(target) }
    }

    Column(
        modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight(0.82f)
            .width(26.dp)
            .padding(end = 4.dp)
            .clip(RoundedCornerShape(50))
            .background(if (active != null) Palette.SurfaceHigh.copy(alpha = 0.85f) else Color.Transparent)
            .pointerInput(Unit) {
                barHeight = size.height.toFloat()
                detectTapGestures(onPress = { jump(it.y); tryAwaitRelease(); active = null })
            }
            .pointerInput(Unit) {
                barHeight = size.height.toFloat()
                detectVerticalDragGestures(
                    onDragStart = { jump(it.y) },
                    onDragEnd = { active = null },
                    onDragCancel = { active = null },
                ) { change, _ -> change.consume(); jump(change.position.y) }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
    ) {
        LETTERS.forEach { l ->
            Text(
                l.toString(), fontSize = 10.sp, lineHeight = 10.sp,
                fontWeight = if (l == active) FontWeight.Black else FontWeight.Medium,
                color = when {
                    l == active -> Palette.Accent
                    index.containsKey(l) -> Palette.TextPrimary.copy(alpha = 0.85f)
                    else -> Palette.TextSecondary.copy(alpha = 0.35f)
                },
            )
        }
    }

    AnimatedVisibility(
        visible = active != null,
        enter = fadeIn() + scaleIn(initialScale = 0.6f),
        exit = fadeOut() + scaleOut(targetScale = 0.6f),
        modifier = Modifier.align(Alignment.Center).offset(x = 0.dp),
    ) {
        Box(
            Modifier.size(84.dp).clip(CircleShape).background(Palette.Accent),
            contentAlignment = Alignment.Center,
        ) { Text(active?.toString() ?: "", fontSize = 40.sp, fontWeight = FontWeight.Black, color = Color.White) }
    }
}
