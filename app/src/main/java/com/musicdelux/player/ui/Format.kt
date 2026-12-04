package com.musicdelux.player.ui

import java.text.Normalizer

fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun formatTotal(ms: Long): String {
    val min = ms / 60_000
    return if (min >= 60) "${min / 60} h ${min % 60} min" else "$min min"
}

fun songsLabel(n: Int) = if (n == 1) "1 canción" else "$n canciones"

private val marks = Regex("\\p{Mn}+")
fun String.normalized(): String = marks.replace(Normalizer.normalize(lowercase(), Normalizer.Form.NFD), "")
