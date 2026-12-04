package com.musicdelux.player.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.AuxEffectInfo
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import android.os.Bundle
import com.musicdelux.player.R
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.musicdelux.player.MainActivity
import com.musicdelux.player.LockScreenActivity
import com.musicdelux.player.MusicApp
import com.musicdelux.player.widget.MusicWidget
import com.musicdelux.player.widget.WidgetState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Servicio de reproducción con fundido cruzado real: usa dos reproductores.
 * Al acercarse el final de una canción, el reproductor en espera arranca la siguiente
 * con volumen 0 y ambos se cruzan (curva de igual potencia), como en Spotify.
 * La sesión multimedia se mueve al reproductor nuevo, así que la notificación y la UI
 * muestran la siguiente canción desde el inicio del fundido.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    companion object {
        private const val ACTION_FAVORITE = "musicdelux.FAVORITE"
        private const val ACTION_CLOSE = "musicdelux.CLOSE"
        private val CMD_FAVORITE = SessionCommand(ACTION_FAVORITE, Bundle.EMPTY)
        private val CMD_CLOSE = SessionCommand(ACTION_CLOSE, Bundle.EMPTY)
        /** Volumen del usuario (p. ej. el desvanecido del temporizador), 0..1 en "v". */
        const val ACTION_VOLUME = "musicdelux.VOLUME"
        val CMD_VOLUME = SessionCommand(ACTION_VOLUME, Bundle.EMPTY)
    }

    private var session: MediaLibrarySession? = null
    private val tree by lazy { LibraryTree(container.repository) }
    /** Volumen elegido por el usuario/temporizador; se multiplica por la normalización. */
    private var userVolume = 1f
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val container get() = MusicApp.instance.container
    private var lastRecordedId: String? = null
    private var transitionId: String? = null

    private lateinit var active: ExoPlayer
    private lateinit var standby: ExoPlayer
    private var fadeJob: Job? = null
    private var fadingOut: ExoPlayer? = null

    private val attrs = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .build()

    private fun buildPlayer(handleFocus: Boolean, audioSessionId: Int): ExoPlayer {
        return ExoPlayer.Builder(this)
            .setAudioAttributes(attrs, handleFocus)
            .setHandleAudioBecomingNoisy(true) // pausa al desconectar audífonos
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
            .also { it.audioSessionId = audioSessionId }
    }

    // ---------------- Volumen (normalización + usuario) ----------------

    private fun currentId(p: Player) = p.currentMediaItem?.mediaId?.toLongOrNull()

    /** Volumen que debe tener el reproductor para su canción actual. */
    private fun targetVolume(p: Player): Float {
        val id = currentId(p)
        val norm = if (container.prefs.normalizeVolume.value && id != null) container.loudness.volumeFactor(id) else 1f
        return userVolume * norm
    }

    private fun applyVolume() {
        if (fadeJob != null || rampJob?.isActive == true) return
        active.volume = targetVolume(active)
    }

    /** Mide (si hace falta) la canción actual y la siguiente para tenerlas listas. */
    private fun prepareLoudness() {
        if (!container.prefs.normalizeVolume.value) return
        currentId(active)?.let(container.loudness::ensure)
        val next = active.nextMediaItemIndex
        if (next != C.INDEX_UNSET) active.getMediaItemAt(next).mediaId.toLongOrNull()?.let(container.loudness::ensure)
    }

    override fun onCreate() {
        super.onCreate()
        // Ambos reproductores comparten la sesión de audio: el ecualizador se aplica a los dos.
        val audioSession = (getSystemService(AUDIO_SERVICE) as AudioManager).generateAudioSessionId()
        active = buildPlayer(handleFocus = true, audioSession)
        standby = buildPlayer(handleFocus = false, audioSession)

        val effects = container.effects
        effects.auxBinder = { id, level ->
            listOf(active, standby).forEach { it.setAuxEffectInfo(AuxEffectInfo(id, level)) }
        }
        effects.attach(audioSession)

        listOf(active, standby).forEach { it.addListener(listenerFor(it)) }
        androidx.core.content.ContextCompat.registerReceiver(
            this, screenOff, android.content.IntentFilter(Intent.ACTION_SCREEN_OFF), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        session = MediaLibrarySession.Builder(this, active, libraryCallback)
            .setSessionActivity(openApp)
            .setBitmapLoader(ArtworkBitmapLoader(this) { id -> container.repository.song(id) })
            .setCustomLayout(customLayout(false))
            .build()

        container.ensureLibrary()
        restoreQueue(active)
        scope.launch {
            var tick = 0
            while (isActive) {
                delay(200)
                checkCrossfade()
                if (++tick % 5 == 0 && active.isPlaying) updateWidgetProgress()
                if (tick % 150 == 0 && active.isPlaying) flushListen(active) // cada 30 s, por si se cierra de golpe
            }
        }
        // El widget también refleja favoritos y etiquetas editadas.
        scope.launch { container.repository.favoriteIds.collect { pushWidget(); updateFavoriteButton() } }
        scope.launch { container.repository.songsById.collect { refreshQueueMetadata(); pushWidget() } }
        scope.launch { container.prefs.widgetCover.collect { pushWidget() } }
        scope.launch {
            container.prefs.skipSilence.collect { v -> listOf(active, standby).forEach { it.skipSilenceEnabled = v } }
        }
        scope.launch { container.prefs.normalizeVolume.collect { prepareLoudness(); applyVolume() } }
        scope.launch { container.loudness.lufs.collect { applyVolume() } }
    }

    private val libraryCallback = object : MediaLibrarySession.Callback {
                override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
                    val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                        .add(CMD_FAVORITE).add(CMD_CLOSE).add(CMD_VOLUME).build()
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(commands)
                        .setCustomLayout(customLayout(isCurrentFavorite()))
                        .build()
                }

                override fun onCustomCommand(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    customCommand: SessionCommand,
                    args: Bundle,
                ): ListenableFuture<SessionResult> {
                    when (customCommand.customAction) {
                        ACTION_FAVORITE -> active.currentMediaItem?.mediaId?.toLongOrNull()?.let { container.repository.toggleFavorite(it) }
                        ACTION_CLOSE -> { active.pause(); active.stop() }
                        ACTION_VOLUME -> {
                            userVolume = args.getFloat("v", 1f).coerceIn(0f, 1f)
                            fadingOut?.let { /* durante un fundido manda la rampa */ } ?: run { rampJob?.cancel(); applyVolume() }
                        }
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                ): ListenableFuture<MutableList<MediaItem>> {
                    val repo = container.repository
                    val resolved = mediaItems.mapNotNull { item ->
                        item.mediaId.toLongOrNull()?.let { repo.song(it) }?.toMediaItem()
                            ?: item.takeIf { it.localConfiguration != null }
                    }.toMutableList()
                    return Futures.immediateFuture(resolved)
                }

                override fun onSetMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>,
                    startIndex: Int,
                    startPositionMs: Long,
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                    // Android Auto: al tocar una canción de una lista se reproduce toda la lista.
                    val single = mediaItems.singleOrNull()?.mediaId?.let(tree::expand)
                    if (single != null) {
                        val (songs, idx) = single
                        return Futures.immediateFuture(
                            MediaSession.MediaItemsWithStartPosition(songs.map { it.toMediaItem() }, idx, 0L)
                        )
                    }
                    val repo = container.repository
                    val resolved = mediaItems.mapNotNull { item ->
                        item.mediaId.toLongOrNull()?.let { repo.song(it) }?.toMediaItem()
                            ?: item.takeIf { it.localConfiguration != null }
                    }
                    return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(resolved, startIndex.coerceIn(0, (resolved.size - 1).coerceAtLeast(0)), startPositionMs))
                }

                override fun onGetLibraryRoot(
                    session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?,
                ): ListenableFuture<LibraryResult<MediaItem>> = Futures.immediateFuture(LibraryResult.ofItem(tree.root(), params))

                override fun onGetChildren(
                    session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String,
                    page: Int, pageSize: Int, params: LibraryParams?,
                ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                    val all = tree.children(parentId)
                    val from = (page * pageSize).coerceIn(0, all.size)
                    val to = (from + pageSize).coerceIn(from, all.size)
                    return Futures.immediateFuture(LibraryResult.ofItemList(ImmutableList.copyOf(all.subList(from, to)), params))
                }

                override fun onGetItem(
                    session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String,
                ): ListenableFuture<LibraryResult<MediaItem>> {
                    val item = tree.item(mediaId)
                    return Futures.immediateFuture(
                        if (item != null) LibraryResult.ofItem(item, null) else LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
                    )
                }
            }

    // ---------------- Botones de la notificación / controles multimedia del sistema ----------------

    private fun isCurrentFavorite(): Boolean {
        if (!::active.isInitialized) return false
        val id = active.currentMediaItem?.mediaId?.toLongOrNull() ?: return false
        return id in container.repository.favoriteIds.value
    }

    private var lastFavButton: Boolean? = null

    /** Cambia el corazón (lleno/vacío) en la notificación y en los controles del sistema. */
    private fun updateFavoriteButton() {
        val fav = isCurrentFavorite()
        if (fav == lastFavButton) return
        lastFavButton = fav
        session?.setCustomLayout(customLayout(fav))
    }

    private fun customLayout(favorite: Boolean): List<CommandButton> = listOf(
        CommandButton.Builder()
            .setDisplayName(if (favorite) "Quitar de favoritos" else "Añadir a favoritos")
            .setIconResId(if (favorite) R.drawable.ic_w_fav else R.drawable.ic_w_fav_border)
            .setSessionCommand(CMD_FAVORITE)
            .build(),
        CommandButton.Builder()
            .setDisplayName("Detener")
            .setIconResId(R.drawable.ic_w_close)
            .setSessionCommand(CMD_CLOSE)
            .build(),
    )

    // ---------------- Widget ----------------

    private fun pushWidget() {
        if (!::active.isInitialized || !MusicWidget.hasWidgets(this)) return
        val p = active
        val song = p.currentMediaItem?.mediaId?.toLongOrNull()?.let { container.repository.song(it) }
            ?: if (p.mediaItemCount == 0) null else return
        val fav = song != null && song.id in container.repository.favoriteIds.value
        MusicWidget.push(this, WidgetState.of(song, p.playWhenReady, fav, progressOf(p)))
    }

    private fun progressOf(p: Player): Int {
        val d = p.duration
        return if (d > 0) (p.currentPosition * 1000 / d).toInt().coerceIn(0, 1000) else 0
    }

    private fun updateWidgetProgress() {
        if (MusicWidget.hasWidgets(this)) MusicWidget.pushProgress(this, progressOf(active))
    }

    private fun listenerFor(player: ExoPlayer) = object : Player.Listener {
        override fun onEvents(p: Player, events: Player.Events) {
            if (player !== active) return
            if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) updateFavoriteButton()
            if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED)) prepareLoudness()
            if (events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_PLAY_WHEN_READY_CHANGED,
                    Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_METADATA_CHANGED,
                )
            ) pushWidget()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (player !== active) return
            // Solo se actualizó la información de la misma canción (p. ej. nueva portada): nada más que hacer.
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && mediaItem?.mediaId != null &&
                mediaItem.mediaId == transitionId) return
            transitionId = mediaItem?.mediaId
            lastRecordedId = null
            if (player.playWhenReady) recordCurrent(player)
            flushListen(player)
            saveQueue(player)
            extendIfEnding(player)
            val song = mediaItem?.mediaId?.toLongOrNull()?.let { container.repository.song(it) }
            container.effects.applyGenre(song?.genre)
            applySongMemory(player, song, reason)
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) {
                // Salto manual: termina cualquier fundido y entra con una apertura suave.
                finishCrossfade()
                if (container.prefs.crossfadeSec.value > 0) rampIn(player, 450) else applyVolume()
            } else applyVolume() // transición sin pausas: ajusta la normalización de la nueva canción
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (player !== active) return
            // Al dejar una canción larga, se guarda dónde se quedó (o se olvida si terminó).
            if (oldPosition.mediaItemIndex != newPosition.mediaItemIndex || oldPosition.mediaItem?.mediaId != newPosition.mediaItem?.mediaId) {
                val id = oldPosition.mediaItem?.mediaId?.toLongOrNull() ?: return
                val dur = container.repository.song(id)?.duration ?: return
                val pos = if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) dur else oldPosition.positionMs
                container.songMemory.savePosition(id, pos, dur)
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (player !== active) return
            if (isPlaying) recordCurrent(player)
            flushListen(player)
            if (!isPlaying) {
                saveCurrentPosition(player)
                saveQueue(player)
                if (!player.playWhenReady) finishCrossfade() // el usuario pausó durante el fundido
            }
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            if (player === active) container.effects.attach(audioSessionId)
        }
    }

    // ---------------- Memoria por canción ----------------

    /** Velocidad general (la que se usa cuando la canción no tiene una propia). */
    private var generalParams: androidx.media3.common.PlaybackParameters? = null

    private fun applySongMemory(p: ExoPlayer, song: com.musicdelux.player.data.Song?, reason: Int) {
        val mem = container.songMemory
        val own = song?.let { mem.speedOf(it.id) }
        if (own != null) {
            if (generalParams == null) generalParams = p.playbackParameters
            p.playbackParameters = androidx.media3.common.PlaybackParameters(own.first, own.second)
        } else generalParams?.let { p.playbackParameters = it; generalParams = null }

        // Archivos largos: seguir donde se quedó.
        if (song != null && mem.isLong(song.duration) && reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT) {
            val pos = mem.positionOf(song.id)
            if (pos > 0 && p.currentPosition < 5_000) p.seekTo(pos)
        }
    }

    private fun saveCurrentPosition(p: Player) {
        val id = p.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        val dur = container.repository.song(id)?.duration ?: return
        container.songMemory.savePosition(id, p.currentPosition, dur)
    }

    // ---------------- Reproducción sin fin ----------------

    /** Si suena la última de la cola (sin repetir), añade canciones parecidas para que no pare. */
    private fun extendIfEnding(p: ExoPlayer) {
        if (!container.prefs.endless.value) return
        if (p.mediaItemCount == 0 || p.currentMediaItemIndex < p.mediaItemCount - 1) return
        if (p.repeatMode != Player.REPEAT_MODE_OFF) return
        val repo = container.repository
        val current = p.currentMediaItem?.mediaId?.toLongOrNull()?.let { repo.song(it) } ?: return
        val inQueue = (0 until p.mediaItemCount).mapNotNull { p.getMediaItemAt(it).mediaId.toLongOrNull() }.toSet()
        val picks = com.musicdelux.player.data.Endless.pick(current, repo.songs.value, repo.playCounts.value, inQueue)
        if (picks.isNotEmpty()) p.addMediaItems(picks.map { it.toMediaItem() })
    }

    // ---------------- Fundido cruzado ----------------

    private fun checkCrossfade() {
        val fadeMs = container.prefs.crossfadeSec.value * 1000L
        if (fadeMs <= 0 || fadeJob != null) return
        val p = active
        if (!p.isPlaying || p.repeatMode == Player.REPEAT_MODE_ONE || !p.hasNextMediaItem()) return
        val duration = p.duration
        if (duration == C.TIME_UNSET || duration < fadeMs * 2 + 3000) return // canciones muy cortas: sin fundido
        if (container.prefs.gaplessAlbums.value && isContinuousAlbum(p)) return // pista siguiente del mismo disco: sin fundido
        val remaining = ((duration - p.currentPosition) / p.playbackParameters.speed).toLong()
        if (remaining in 1..fadeMs) startCrossfade(remaining)
    }

    private fun isContinuousAlbum(p: Player): Boolean {
        val repo = container.repository
        val cur = currentId(p)?.let(repo::song) ?: return false
        val next = p.getMediaItemAt(p.nextMediaItemIndex).mediaId.toLongOrNull()?.let(repo::song) ?: return false
        return cur.albumId == next.albumId && cur.track > 0 && next.track % 1000 == cur.track % 1000 + 1
    }

    private fun startCrossfade(fadeMs: Long) {
        val old = active
        val next = standby
        val items = (0 until old.mediaItemCount).map(old::getMediaItemAt)
        val nextIndex = old.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET) return

        active = next
        standby = old
        fadingOut = old
        lastRecordedId = null

        next.setMediaItems(items, nextIndex, 0L)
        next.repeatMode = old.repeatMode
        next.shuffleModeEnabled = old.shuffleModeEnabled
        next.playbackParameters = old.playbackParameters
        next.volume = 0f
        old.pauseAtEndOfMediaItems = true // el saliente no debe avanzar a otra canción
        old.setAudioAttributes(attrs, false) // libera el foco de audio sin pausarse
        next.setAudioAttributes(attrs, true)
        next.prepare()
        next.play()
        session?.player = next
        pushWidget()
        updateFavoriteButton()

        val startOld = old.volume
        val endNew = targetVolume(next)
        fadeJob = scope.launch {
            val stepMs = 40L
            val steps = (fadeMs / stepMs).coerceAtLeast(1)
            for (i in 1..steps) {
                val t = i / steps.toFloat()
                next.volume = endNew * sin(t * PI / 2).toFloat()
                old.volume = startOld * cos(t * PI / 2).toFloat()
                delay(stepMs)
            }
            finishCrossfade()
        }
    }

    /** Detiene el reproductor saliente y deja el nuevo a volumen completo. */
    private fun finishCrossfade() {
        val job = fadeJob
        fadeJob = null
        job?.cancel()
        fadingOut?.let { old ->
            old.stop()
            old.clearMediaItems()
            old.pauseAtEndOfMediaItems = false
            old.volume = 1f
        }
        val wasFading = fadingOut != null
        fadingOut = null
        if (wasFading) active.volume = targetVolume(active)
    }

    private var rampJob: Job? = null
    private fun rampIn(player: ExoPlayer, ms: Long) {
        rampJob?.cancel()
        rampJob = scope.launch {
            val steps = (ms / 30).toInt()
            val end = targetVolume(player)
            for (i in 0..steps) {
                player.volume = end * i / steps.toFloat()
                delay(30)
            }
        }
    }

    // ---------------- Historial y cola ----------------

    /**
     * Si cambia la portada o las etiquetas de una canción de la cola, se actualiza su información
     * en el reproductor (sin cortar la música): la notificación y la pantalla de bloqueo se
     * refrescan al instante.
     */
    private fun refreshQueueMetadata() {
        val p = active
        val byId = container.repository.songsById.value
        for (i in 0 until p.mediaItemCount) {
            val item = p.getMediaItemAt(i)
            val song = item.mediaId.toLongOrNull()?.let { byId[it] } ?: continue
            val fresh = song.toMediaItem()
            val a = item.mediaMetadata
            val b = fresh.mediaMetadata
            if (a.artworkUri != b.artworkUri || a.title != b.title || a.artist != b.artist || a.albumTitle != b.albumTitle) {
                runCatching { p.replaceMediaItem(i, fresh) }
            }
        }
    }

    // ---- Tiempo real escuchado ----
    private var listenSongId: Long? = null
    private var listenSince = 0L

    /** Guarda lo que lleva sonando la canción actual y reinicia el contador. */
    private fun flushListen(startNext: Player? = null) {
        val now = android.os.SystemClock.elapsedRealtime()
        listenSongId?.let { id -> container.repository.addListened(id, (now - listenSince).coerceIn(0, 30 * 60_000L)) }
        listenSongId = startNext?.takeIf { it.isPlaying }?.currentMediaItem?.mediaId?.toLongOrNull()
        listenSince = now
    }

    private fun recordCurrent(player: Player) {
        val id = player.currentMediaItem?.mediaId ?: return
        if (id == lastRecordedId) return
        lastRecordedId = id
        id.toLongOrNull()?.let { container.repository.recordPlay(it) }
    }

    private fun saveQueue(player: Player) {
        if (player.mediaItemCount == 0) return
        val ids = (0 until player.mediaItemCount).mapNotNull { player.getMediaItemAt(it).mediaId.toLongOrNull() }
        container.prefs.saveQueue(ids, player.currentMediaItemIndex, player.currentPosition)
    }

    /** Recupera la última cola al abrir la app (sin reproducir automáticamente). */
    private fun restoreQueue(player: ExoPlayer) {
        val saved = container.prefs.loadQueue() ?: return
        scope.launch {
            val repo = container.repository
            repo.hasScanned.first { it }
            if (player.mediaItemCount > 0) return@launch
            val (ids, index, pos) = saved
            val items = ids.mapNotNull { repo.song(it)?.toMediaItem() }
            if (items.isEmpty()) return@launch
            val startId = ids.getOrNull(index)?.toString()
            val start = items.indexOfFirst { it.mediaId == startId }.coerceAtLeast(0)
            player.setMediaItems(items, start, if (items[start].mediaId == startId) pos else 0)
            player.prepare()
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        }
    }

    /**
     * Al apagar la pantalla con música sonando, muestra la pantalla de bloqueo propia (si está
     * activada) con una notificación a pantalla completa, como hacen las alarmas: sin permisos
     * especiales de "mostrar sobre otras apps".
     */
    private val screenOff = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) {
            if (!container.prefs.lockScreen.value || !active.isPlaying) return
            runCatching { showLockScreen() }
        }
    }

    private fun showLockScreen() {
        val nm = getSystemService(android.app.NotificationManager::class.java)
        if (nm.getNotificationChannel(LockScreenActivity.CHANNEL) == null) {
            nm.createNotificationChannel(
                android.app.NotificationChannel(LockScreenActivity.CHANNEL, "Pantalla de bloqueo", android.app.NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null); enableVibration(false); setShowBadge(false)
                    description = "Abre la pantalla de bloqueo de Music Delux al apagar la pantalla"
                },
            )
        }
        val open = PendingIntent.getActivity(
            this, 7, Intent(this, LockScreenActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = androidx.core.app.NotificationCompat.Builder(this, LockScreenActivity.CHANNEL)
            .setSmallIcon(R.drawable.ic_w_note)
            .setContentTitle(active.mediaMetadata.title ?: "Music Delux")
            .setContentText(active.mediaMetadata.artist)
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
            .setCategory(androidx.core.app.NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(open, true)
            .setContentIntent(open)
            .setSilent(true)
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .build()
        nm.notify(LockScreenActivity.NOTIFICATION_ID, n)
    }

    override fun onDestroy() {
        runCatching { flushListen() }
        runCatching { unregisterReceiver(screenOff) }
        if (::active.isInitialized && MusicWidget.hasWidgets(this)) {
            MusicWidget.refresh(this) { it.copy(playing = false) }
        }
        scope.cancel()
        session?.run {
            saveQueue(player)
            release()
        }
        session = null
        if (::active.isInitialized) active.release()
        if (::standby.isInitialized) standby.release()
        container.effects.release()
        container.effects.auxBinder = null
        super.onDestroy()
    }
}
