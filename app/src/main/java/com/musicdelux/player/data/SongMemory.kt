package com.musicdelux.player.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lo que se recuerda por canción:
 * - Velocidad y tono propios ("Recordar para esta canción").
 * - Posición de los archivos largos (podcasts, audiolibros, mixes de más de 20 min).
 */
class SongMemory(context: Context) {
    private val speeds = context.getSharedPreferences("song_speed", Context.MODE_PRIVATE)
    private val positions = context.getSharedPreferences("song_position", Context.MODE_PRIVATE)

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    /** (velocidad, tono) guardados para la canción, o null. */
    fun speedOf(id: Long): Pair<Float, Float>? {
        val v = speeds.getString(id.toString(), null) ?: return null
        val parts = v.split(',').mapNotNull { it.toFloatOrNull() }
        return if (parts.size == 2) parts[0] to parts[1] else null
    }

    fun setSpeed(id: Long, speed: Float, pitch: Float) {
        speeds.edit().putString(id.toString(), "$speed,$pitch").apply(); _version.value++
    }

    fun clearSpeed(id: Long) {
        speeds.edit().remove(id.toString()).apply(); _version.value++
    }

    fun isLong(durationMs: Long) = durationMs >= LONG_MS

    fun positionOf(id: Long): Long = positions.getLong(id.toString(), 0L)

    /** Guarda dónde se quedó; si está al principio o casi al final, se olvida. */
    fun savePosition(id: Long, positionMs: Long, durationMs: Long) {
        if (!isLong(durationMs)) return
        val e = positions.edit()
        if (positionMs < 30_000 || positionMs > durationMs - 30_000) e.remove(id.toString()) else e.putLong(id.toString(), positionMs)
        e.apply()
    }

    companion object {
        const val LONG_MS = 20 * 60_000L
    }
}
