package com.musicdelux.player.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.musicdelux.player.MainActivity
import com.musicdelux.player.MusicApp
import com.musicdelux.player.R
import com.musicdelux.player.data.CoverFixer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Mantiene vivo "Arreglar portadas / fotos de artistas de todo" aunque se cierre la app,
 * con una notificación que muestra el progreso. Se detiene solo al terminar.
 */
class CoverFixService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val covers get() = MusicApp.instance.container.covers
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) covers.cancel()
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Descargas de portadas", NotificationManager.IMPORTANCE_LOW))
        }
        ServiceCompat.startForeground(
            this, ID, build(covers.state.value),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        if (!started) {
            started = true
            scope.launch {
                kotlinx.coroutines.flow.combine(covers.state, covers.busy) { st, busy -> st to busy }.collect { (st, busy) ->
                    if (busy) {
                        if (st is CoverFixer.State.Running) nm.notify(ID, build(st))
                    } else {
                        ServiceCompat.stopForeground(this@CoverFixService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                        if (st is CoverFixer.State.Finished && st.message == null) nm.notify(ID + 1, build(st))
                        stopSelf()
                        cancel()
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun build(st: CoverFixer.State): android.app.Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentIntent(open)
            .setSilent(true)
            .setOnlyAlertOnce(true)
        when (st) {
            is CoverFixer.State.Running -> {
                val what = if (st.artists) "fotos de artistas" else "portadas"
                val cancel = PendingIntent.getService(
                    this, 1, Intent(this, CoverFixService::class.java).setAction(ACTION_CANCEL),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                b.setContentTitle("Buscando $what… ${st.done}/${st.total}")
                    .setContentText("${st.fixed} mejoradas hasta ahora")
                    .setProgress(st.total.coerceAtLeast(1), st.done, st.total == 0)
                    .setOngoing(true)
                    .addAction(0, "Detener", cancel)
            }
            is CoverFixer.State.Finished -> b
                .setContentTitle(if (st.artists) "Fotos de artistas listas" else "Portadas listas")
                .setContentText("${st.fixed} mejoradas" + if (st.notFound > 0) " · ${st.notFound} sin resultados" else "")
                .setAutoCancel(true)
            else -> b.setContentTitle("Preparando…").setProgress(0, 0, true)
        }
        return b.build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "cover_fix"
        private const val ID = 4201
        private const val ACTION_CANCEL = "com.musicdelux.player.COVER_FIX_CANCEL"
    }
}
