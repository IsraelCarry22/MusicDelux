package com.musicdelux.player.playback

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.musicdelux.player.data.MusicRepository
import com.musicdelux.player.data.Prefs
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import com.musicdelux.player.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch

/** Puente entre la UI y el servicio de reproducción (MediaController). */
class PlayerConnection(
    private val context: Context,
    private val repo: MusicRepository,
    private val prefs: Prefs,
    private val scope: CoroutineScope,
) {
    private var controller: MediaController? = null
    private var connecting = false
    private val pending = ArrayDeque<(MediaController) -> Unit>()

    private val _current = MutableStateFlow<Song?>(null)
    val currentSong: StateFlow<Song?> = _current.asStateFlow()
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()
    /**
     * Aleatorio "de verdad": en vez de un orden oculto, la cola se revuelve, así la lista de la cola
     * muestra exactamente lo que sonará después. Al desactivarlo se recupera el orden original.
     */
    private val _shuffle = MutableStateFlow(prefs.shuffleOn)
    val shuffle: StateFlow<Boolean> = _shuffle.asStateFlow()
    private var original: List<Long> = if (prefs.shuffleOn) prefs.shuffleOriginal else emptyList()

    /** Se emite al empezar a reproducir algo desde la app: la UI abre el reproductor. */
    private val _openRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val openRequests: SharedFlow<Unit> = _openRequests
    private val _repeat = MutableStateFlow(Player.REPEAT_MODE_OFF)
    val repeatMode: StateFlow<Int> = _repeat.asStateFlow()
    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue: StateFlow<List<Song>> = _queue.asStateFlow()
    private val _index = MutableStateFlow(0)
    val currentIndex: StateFlow<Int> = _index.asStateFlow()
    private val _duration = MutableStateFlow(0L)
    val duration: StateFlow<Long> = _duration.asStateFlow()
    private val _params = MutableStateFlow(PlaybackParameters.DEFAULT)
    val playbackParameters: StateFlow<PlaybackParameters> = _params.asStateFlow()

    /** Posición actual, emitida periódicamente. */
    val position: Flow<Long> = flow {
        while (true) {
            emit(controller?.currentPosition ?: 0L)
            delay(if (_isPlaying.value) 200 else 600)
        }
    }

    init {
        // Si cambian los datos de las canciones (p. ej. etiquetas editadas), refresca la UI.
        scope.launch { repo.songsById.collect { controller?.let(::sync) } }
    }

    fun currentPosition(): Long = controller?.currentPosition ?: 0L

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            sync(player)
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            // Aleatorio activado desde fuera (auriculares, Android Auto…): lo convertimos en cola revuelta.
            val c = controller ?: return
            if (shuffleModeEnabled) {
                c.shuffleModeEnabled = false
                if (!_shuffle.value) applyShuffle(c, true)
            }
        }
    }

    fun connect() {
        if (controller != null || connecting) return
        connecting = true
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        scope.launch {
            val c = runCatching { MediaController.Builder(context, token).buildAsync().await() }.getOrNull()
            connecting = false
            if (c == null) return@launch
            controller = c
            c.addListener(listener)
            sync(c)
            while (pending.isNotEmpty()) pending.removeFirst().invoke(c)
        }
    }

    private fun withController(block: (MediaController) -> Unit) {
        val c = controller
        if (c != null) block(c) else {
            pending.addLast(block); connect()
        }
    }

    private fun sync(p: Player) {
        val items = (0 until p.mediaItemCount).map { p.getMediaItemAt(it) }
        _queue.value = items.mapNotNull { it.mediaId.toLongOrNull()?.let(repo::song) }
        val currentId = p.currentMediaItem?.mediaId?.toLongOrNull()
        if (abSongId != null && currentId != abSongId) clearAb()
        _current.value = currentId?.let(repo::song)
        _index.value = _queue.value.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
        _isPlaying.value = p.isPlaying || (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING)
        _repeat.value = p.repeatMode
        _duration.value = p.duration.takeIf { it > 0 } ?: (_current.value?.duration ?: 0L)
        _params.value = p.playbackParameters
    }

    // ---------- Acciones ----------

    /**
     * Reproduce [songs] empezando por [startIndex]. Con aleatorio activo (o [shuffle] = true) la canción
     * elegida suena primero y el resto se revuelve en la cola. [open] abre la pantalla del reproductor.
     */
    fun playSongs(songs: List<Song>, startIndex: Int = 0, shuffle: Boolean? = null, open: Boolean = true) {
        if (songs.isEmpty()) return
        val on = shuffle ?: _shuffle.value
        withController { c ->
            c.shuffleModeEnabled = false
            val first = if (shuffle == true) songs.indices.random() else startIndex.coerceIn(songs.indices)
            val list = if (on) listOf(songs[first]) + songs.filterIndexed { i, _ -> i != first }.shuffled() else songs
            setShuffleState(on, songs.map { it.id })
            c.setMediaItems(list.map { it.toMediaItem() }, if (on) 0 else first, 0L)
            c.prepare()
            c.play()
        }
        if (open) _openRequests.tryEmit(Unit)
    }

    fun shuffleAll(songs: List<Song>) = playSongs(songs, shuffle = true)

    private fun setShuffleState(on: Boolean, orig: List<Long>) {
        _shuffle.value = on
        original = if (on) orig else emptyList()
        prefs.shuffleOn = on
        prefs.shuffleOriginal = original
    }

    /** Revuelve (o vuelve a ordenar) la cola sin cortar la canción que suena. */
    private fun applyShuffle(c: MediaController, on: Boolean) {
        val n = c.mediaItemCount
        val items = (0 until n).map(c::getMediaItemAt)
        val cur = c.currentMediaItemIndex.coerceIn(0, (n - 1).coerceAtLeast(0))
        val orig = original
        setShuffleState(on, items.mapNotNull { it.mediaId.toLongOrNull() })
        if (n < 2) return
        val (before, after) = if (on) {
            emptyList<MediaItem>() to items.filterIndexed { i, _ -> i != cur }.shuffled()
        } else {
            if (orig.isEmpty()) return
            // Orden original; lo que se añadió mientras estaba revuelto va al final.
            val used = BooleanArray(n)
            val order = ArrayList<Int>(n)
            for (id in orig) {
                val idx = items.indices.firstOrNull { !used[it] && items[it].mediaId == id.toString() } ?: continue
                used[idx] = true; order += idx
            }
            items.indices.filterTo(order) { !used[it] }
            val k = order.indexOf(cur)
            order.subList(0, k).map(items::get) to order.subList(k + 1, order.size).map(items::get)
        }
        if (cur < n - 1) c.removeMediaItems(cur + 1, n)
        if (cur > 0) c.removeMediaItems(0, cur)
        if (after.isNotEmpty()) c.addMediaItems(1, after)
        if (before.isNotEmpty()) c.addMediaItems(0, before)
    }

    fun playNext(songs: List<Song>) = withController { c ->
        if (c.mediaItemCount == 0) return@withController playSongs(songs)
        c.addMediaItems(c.currentMediaItemIndex + 1, songs.map { it.toMediaItem() })
    }

    fun addToQueue(songs: List<Song>) = withController { c ->
        if (c.mediaItemCount == 0) return@withController playSongs(songs)
        c.addMediaItems(songs.map { it.toMediaItem() })
    }

    fun togglePlay() = withController { c ->
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition(c.currentMediaItemIndex)
            c.play()
        }
    }

    fun pause() = withController { it.pause() }
    /** Reanuda la cola guardada (acceso directo "Continuar"). */
    fun resume() = withController { startPlaying(it) }
    /** Siguiente / anterior: siempre empieza a sonar, aunque estuviera en pausa. */
    fun next() = withController { c -> c.seekToNextMediaItem(); startPlaying(c) }
    fun previous() = withController { c -> c.seekToPrevious(); startPlaying(c) }

    private fun startPlaying(c: MediaController) {
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        c.play()
    }
    fun seekTo(ms: Long) = withController { it.seekTo(ms) }
    fun seekBy(deltaMs: Long) = withController { c ->
        c.seekTo((c.currentPosition + deltaMs).coerceIn(0, c.duration.coerceAtLeast(0)))
    }
    fun toggleShuffle() = withController { c -> applyShuffle(c, !_shuffle.value) }
    fun cycleRepeat() = withController { c ->
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }
    fun skipToQueueIndex(i: Int) = withController { c ->
        if (i in 0 until c.mediaItemCount) { c.seekToDefaultPosition(i); c.play() }
    }
    fun removeFromQueue(i: Int) = withController { c -> if (i in 0 until c.mediaItemCount) c.removeMediaItem(i) }
    fun moveQueueItem(from: Int, to: Int) = withController { c ->
        if (from in 0 until c.mediaItemCount && to in 0 until c.mediaItemCount) c.moveMediaItem(from, to)
    }
    /** Quita de la cola las canciones indicadas (p. ej. tras borrarlas del teléfono). */
    fun removeSongs(ids: Set<Long>) = withController { c ->
        for (i in c.mediaItemCount - 1 downTo 0) {
            if (c.getMediaItemAt(i).mediaId.toLongOrNull() in ids) c.removeMediaItem(i)
        }
    }

    /** Detiene la reproducción y oculta la notificación. */
    fun stop() = withController { c -> c.pause(); c.stop() }

    fun clearQueue() = withController { it.clearMediaItems() }

    fun setPlaybackParameters(speed: Float, pitch: Float) = withController {
        it.playbackParameters = PlaybackParameters(speed, pitch)
    }

    /** Volumen del usuario (lo usa el temporizador); el servicio lo combina con la normalización. */
    fun setVolume(v: Float) = withController {
        it.sendCustomCommand(PlaybackService.CMD_VOLUME, android.os.Bundle().apply { putFloat("v", v.coerceIn(0f, 1f)) })
    }

    // ---------- Repetir tramo A‑B ----------

    private val _abA = MutableStateFlow<Long?>(null)
    val abA: StateFlow<Long?> = _abA.asStateFlow()
    private val _abB = MutableStateFlow<Long?>(null)
    val abB: StateFlow<Long?> = _abB.asStateFlow()
    private var abJob: kotlinx.coroutines.Job? = null
    private var abSongId: Long? = null

    /** 1.er toque: punto A · 2.º: punto B (empieza a repetir) · 3.º: quitar. */
    fun abCycle() {
        val pos = currentPosition()
        when {
            _abA.value == null -> { _abA.value = pos; abSongId = _current.value?.id }
            _abB.value == null -> {
                val a = _abA.value!!
                if (pos <= a + 500) { clearAb(); return }
                _abB.value = pos
                startAbLoop()
            }
            else -> clearAb()
        }
    }

    fun clearAb() {
        abJob?.cancel(); abJob = null
        _abA.value = null; _abB.value = null; abSongId = null
    }

    private fun startAbLoop() {
        abJob?.cancel()
        abJob = scope.launch {
            while (true) {
                val a = _abA.value ?: break
                val b = _abB.value ?: break
                if (_current.value?.id != abSongId) { clearAb(); break }
                val c = controller ?: break
                if (c.currentPosition >= b || c.currentPosition < a - 1500) c.seekTo(a)
                delay(40)
            }
        }
    }

    @Suppress("unused")
    private fun MediaItem.songId() = mediaId.toLongOrNull()
}
