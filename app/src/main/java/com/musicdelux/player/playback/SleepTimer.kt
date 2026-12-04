package com.musicdelux.player.playback

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Temporizador de apagado con desvanecimiento suave del volumen. */
class SleepTimer(private val scope: CoroutineScope, private val player: PlayerConnection) {
    private val _endsAt = MutableStateFlow<Long?>(null)
    val endsAt: StateFlow<Long?> = _endsAt.asStateFlow()
    private var job: Job? = null

    fun start(minutes: Int) {
        job?.cancel()
        val end = System.currentTimeMillis() + minutes * 60_000L
        _endsAt.value = end
        job = scope.launch {
            val fadeMs = 15_000L
            delay((end - System.currentTimeMillis() - fadeMs).coerceAtLeast(0))
            val steps = 30
            for (i in steps downTo 0) {
                player.setVolume(i / steps.toFloat())
                delay(fadeMs / steps)
            }
            player.pause()
            delay(300)
            player.setVolume(1f)
            _endsAt.value = null
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
        _endsAt.value = null
        player.setVolume(1f)
    }
}
