package com.musicdelux.player

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.musicdelux.player.ui.MusicDeluxApp
import com.musicdelux.player.ui.PermissionScreen
import com.musicdelux.player.ui.theme.MusicDeluxTheme

/** Intents que llegan a la app (compartir imagen/texto, accesos directos del icono). */
object IncomingIntents {
    val pending = kotlinx.coroutines.flow.MutableStateFlow<android.content.Intent?>(null)

    fun offer(intent: android.content.Intent?) {
        val a = intent?.action ?: return
        if (a == android.content.Intent.ACTION_SEND || a.startsWith("com.musicdelux.player.")) pending.value = intent
    }
}

class MainActivity : ComponentActivity() {

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        IncomingIntents.offer(intent)
    }

    private val audioPermission =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    private fun hasAudioPermission() =
        ContextCompat.checkSelfPermission(this, audioPermission) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val container = (application as MusicApp).container
        if (savedInstanceState == null) IncomingIntents.offer(intent)

        setContent {
            MusicDeluxTheme {
                var granted by remember { mutableStateOf(hasAudioPermission()) }
                val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                    granted = hasAudioPermission()
                }
                LaunchedEffect(granted) {
                    if (granted) {
                        container.player.connect()
                        container.repository.watchMediaStore()
                        if (!container.repository.hasScanned.value) container.repository.scan()
                    }
                }
                if (granted) {
                    MusicDeluxApp(container)
                } else {
                    PermissionScreen {
                        val perms = buildList {
                            add(audioPermission)
                            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                            if (Build.VERSION.SDK_INT <= 28) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        }
                        launcher.launch(perms.toTypedArray())
                    }
                }
            }
        }
    }
}
