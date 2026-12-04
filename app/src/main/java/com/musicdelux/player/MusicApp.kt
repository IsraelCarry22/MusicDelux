package com.musicdelux.player

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.musicdelux.player.data.ArtworkFetcher
import com.musicdelux.player.data.ArtworkKeyer
import com.musicdelux.player.data.MusicRepository
import com.musicdelux.player.data.Prefs
import com.musicdelux.player.data.db.AppDatabase
import com.musicdelux.player.lyrics.LyricsRepository
import com.musicdelux.player.playback.AudioEffectsManager
import com.musicdelux.player.playback.PlayerConnection
import com.musicdelux.player.playback.SleepTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class MusicApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components {
            add(ArtworkKeyer())
            add(ArtworkFetcher.Factory(this@MusicApp))
        }
        .crossfade(true)
        .build()

    companion object {
        lateinit var instance: MusicApp
            private set
    }
}

/** Dependencias compartidas de la app (inyección manual sencilla). */
class AppContainer(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val prefs = Prefs(app)
    val db = AppDatabase.build(app)
    val repository = MusicRepository(app, db, prefs, scope)
    val effects = AudioEffectsManager(prefs)
    val player = PlayerConnection(app, repository, prefs, scope)
    val sleepTimer = SleepTimer(scope, player)
    val network = com.musicdelux.player.data.NetworkMonitor(app, prefs)
    val lyrics = LyricsRepository(app, prefs, network)
    val artistImages = com.musicdelux.player.data.ArtistImages(app)
    val artistInfo = com.musicdelux.player.data.ArtistInfoRepository(app)
    val songMemory = com.musicdelux.player.data.SongMemory(app)
    val loudness = com.musicdelux.player.data.LoudnessManager(app, db, repository, scope)
    val backup = com.musicdelux.player.data.BackupManager(app, db, repository, prefs, artistImages)
    val updater = com.musicdelux.player.data.Updater(app, prefs, scope, network)
    val covers = com.musicdelux.player.data.CoverFixer(app, repository, prefs, network, scope, artistImages)
    private val appContext = app

    /** Escanea la biblioteca si aún no se ha hecho (p. ej. cuando el widget abre la app en frío). */
    fun ensureLibrary() {
        val perm = if (android.os.Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_AUDIO
        else android.Manifest.permission.READ_EXTERNAL_STORAGE
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(appContext, perm) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted && !repository.hasScanned.value && !repository.isScanning.value) repository.rescan()
    }
}
