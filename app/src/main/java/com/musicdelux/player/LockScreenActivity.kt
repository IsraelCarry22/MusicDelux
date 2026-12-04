package com.musicdelux.player

import android.app.KeyguardManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.musicdelux.player.lyrics.Lyrics
import com.musicdelux.player.ui.components.ArtworkImage
import com.musicdelux.player.ui.theme.Md
import com.musicdelux.player.ui.theme.MusicDeluxTheme
import com.musicdelux.player.ui.theme.Palette
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Pantalla de bloqueo propia: portada grande, la línea de la letra que suena y controles.
 * Aparece al apagar la pantalla mientras suena música (opción en Ajustes). Desliza hacia arriba para salir.
 */
class LockScreenActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        // Ya se mostró: se quita la notificación que la abrió.
        getSystemService(android.app.NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        val c = (application as MusicApp).container
        c.player.connect()
        setContent {
            MusicDeluxTheme { LockScreen(c, onUnlock = ::unlock) }
        }
    }

    companion object {
        const val CHANNEL = "lock_screen"
        const val NOTIFICATION_ID = 4301

        /** ¿Android deja abrir la pantalla de bloqueo? (Android 14+ puede pedirlo en Ajustes). */
        fun canShow(context: android.content.Context): Boolean =
            Build.VERSION.SDK_INT < 34 || context.getSystemService(android.app.NotificationManager::class.java).canUseFullScreenIntent()

        fun permissionSettings(context: android.content.Context): android.content.Intent =
            android.content.Intent(
                android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                android.net.Uri.parse("package:" + context.packageName),
            )
    }

    /** Sale de la pantalla propia y muestra el desbloqueo normal del teléfono. */
    private fun unlock() {
        val km = getSystemService(KeyguardManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && km?.isKeyguardLocked == true) {
            km.requestDismissKeyguard(this, null)
        }
        finish()
    }
}

@Composable
private fun LockScreen(c: AppContainer, onUnlock: () -> Unit) {
    val song by c.player.currentSong.collectAsStateWithLifecycle()
    val playing by c.player.isPlaying.collectAsStateWithLifecycle()
    val s = song
    var lyrics by remember(s?.id) { mutableStateOf<Lyrics?>(null) }
    LaunchedEffect(s?.id) { lyrics = s?.let { c.lyrics.load(it) } }
    var position by remember { mutableLongStateOf(0L) }
    var clock by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val day = SimpleDateFormat("EEEE d 'de' MMMM", Locale("es"))
        while (true) {
            position = c.player.currentPosition()
            clock = fmt.format(Date()) + "\n" + day.format(Date()).replaceFirstChar { it.uppercase() }
            delay(250)
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
            var total = 0f
            detectVerticalDragGestures(onDragEnd = { if (total < -150) onUnlock(); total = 0f }) { _, dy -> total += dy }
        },
    ) {
        if (s != null) ArtworkImage(s, Modifier.fillMaxSize().blur(70.dp), RoundedCornerShape(0.dp))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.85f)))))
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 28.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val (time, date) = clock.split("\n").let { (it.getOrNull(0) ?: "") to (it.getOrNull(1) ?: "") }
            Text(time, color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Light)
            Text(date, color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp)
            Spacer(Modifier.weight(0.6f))
            if (s != null) {
                ArtworkImage(s, Modifier.fillMaxWidth(0.82f).aspectRatio(1f), RoundedCornerShape(20.dp))
                Spacer(Modifier.height(22.dp))
                Text(s.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(s.displayArtist, color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val l = lyrics
                val line = if (l != null && l.synced) {
                    val pos = position + c.lyrics.offset(s.id)
                    l.lines.lastOrNull { it.timeMs <= pos + 150 }?.text
                } else null
                Text(
                    line.orEmpty(), color = Palette.Accent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(52.dp),
                )
            }
            Spacer(Modifier.weight(0.4f))
            Row(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = c.player::previous, Modifier.size(56.dp)) { Icon(Md.SkipPrevious, "Anterior", Modifier.size(34.dp), tint = Color.White) }
                Box(
                    Modifier.size(76.dp).clip(CircleShape).background(Color.White).clickable { c.player.togglePlay() },
                    contentAlignment = Alignment.Center,
                ) { Icon(if (playing) Md.Pause else Md.PlayArrow, "Reproducir", Modifier.size(38.dp), tint = Color.Black) }
                IconButton(onClick = c.player::next, Modifier.size(56.dp)) { Icon(Md.SkipNext, "Siguiente", Modifier.size(34.dp), tint = Color.White) }
            }
            Spacer(Modifier.height(26.dp))
            Text(
                "Desliza hacia arriba para desbloquear", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp,
                modifier = Modifier.clickable(onClick = onUnlock).padding(8.dp),
            )
        }
    }
}
