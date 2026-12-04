package com.musicdelux.player.ui.web

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.musicdelux.player.data.Http
import com.musicdelux.player.data.Song
import com.musicdelux.player.ui.LocalContainer
import com.musicdelux.player.ui.components.AccentButton
import com.musicdelux.player.ui.components.LocalActions
import com.musicdelux.player.ui.theme.Md
import com.musicdelux.player.ui.theme.Palette
import kotlinx.coroutines.launch

/** Qué se busca en el navegador y para qué canciones. */
data class WebRequest(val mode: Mode, val query: String, val songs: List<Song>, val artist: String? = null) {
    enum class Mode { COVER, LYRICS, ARTIST }

    /** Buscar una imagen (portada o foto del artista): mantener pulsada la imagen la usa. */
    val pickImage: Boolean get() = mode != Mode.LYRICS

    val url: String
        get() = when (mode) {
            Mode.COVER -> "https://www.google.com/search?tbm=isch&q=" + Uri.encode("$query portada álbum")
            Mode.LYRICS -> "https://www.google.com/search?q=" + Uri.encode("$query letra")
            Mode.ARTIST -> "https://www.google.com/search?tbm=isch&q=" + Uri.encode("$query cantante")
        }

    companion object {
        fun cover(query: String, songs: List<Song>) = WebRequest(Mode.COVER, query, songs)
        fun lyrics(song: Song) = WebRequest(Mode.LYRICS, "${song.title} ${song.displayArtist}", listOf(song))
        fun artist(name: String) = WebRequest(Mode.ARTIST, name, emptyList(), artist = name)
    }
}

/**
 * Navegador dentro de la app, de respaldo cuando las APIs no encuentran nada.
 * - Portada: abre una imagen y mantenla pulsada → "Usar como portada".
 * - Letra: selecciona y copia el texto → "Usar texto copiado como letra".
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebScreen(req: WebRequest, onClose: () -> Unit) {
    val c = LocalContainer.current
    val actions = LocalActions.current
    val scope = rememberCoroutineScope()
    val online by c.network.online.collectAsStateWithLifecycle()
    var web by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var imageUrl by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val song = req.songs.firstOrNull()

    BackHandler { if (canGoBack) web?.goBack() else onClose() }

    Column(Modifier.fillMaxSize().background(Palette.Background).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Md.Close, "Cerrar") }
            Column(Modifier.weight(1f)) {
                Text(
                    when (req.mode) { WebRequest.Mode.COVER -> "Buscar portada"; WebRequest.Mode.LYRICS -> "Buscar letra"; WebRequest.Mode.ARTIST -> "Buscar imagen del artista" },
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    when {
                        song == null -> req.artist.orEmpty()
                        req.songs.size > 1 -> "${song.displayAlbum} · ${req.songs.size} canciones"
                        else -> "${song.title} · ${song.displayArtist}"
                    },
                    style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { web?.reload() }) { Icon(Md.Refresh, "Recargar") }
        }
        if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, Modifier.fillMaxWidth(), color = Palette.Accent)
        Text(
            when (req.mode) {
                WebRequest.Mode.COVER -> "Abre la imagen en grande y mantenla pulsada para usarla como portada"
                WebRequest.Mode.ARTIST -> "Abre la foto en grande y mantenla pulsada para usarla como imagen del artista"
                WebRequest.Mode.LYRICS -> "Selecciona la letra, cópiala y toca «Usar texto copiado»"
            },
            Modifier.fillMaxWidth().background(Palette.Surface).padding(horizontal = 16.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall, color = Palette.TextSecondary,
        )

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (!online) {
                Text(
                    "Sin conexión a Internet.\nEl navegador se abrirá cuando vuelvas a tener red.",
                    Modifier.align(Alignment.Center).padding(24.dp), textAlign = TextAlign.Center, color = Palette.TextSecondary,
                )
            } else {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                    // Solo páginas web normales: nada de abrir otras apps.
                                    val scheme = request.url.scheme
                                    return scheme != "http" && scheme != "https"
                                }

                                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) { canGoBack = view.canGoBack() }
                                override fun onPageFinished(view: WebView, url: String?) { canGoBack = view.canGoBack(); progress = 100 }
                            }
                            webChromeClient = object : android.webkit.WebChromeClient() {
                                override fun onProgressChanged(view: WebView, newProgress: Int) { progress = newProgress }
                            }
                            if (req.pickImage) {
                                setOnLongClickListener { v ->
                                    val wv = v as WebView
                                    val hit = wv.hitTestResult
                                    when (hit.type) {
                                        WebView.HitTestResult.IMAGE_TYPE -> { imageUrl = hit.extra; true }
                                        WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                                            // Imagen dentro de un enlace: pedir la dirección de la imagen, no del enlace.
                                            val msg = Handler(Looper.getMainLooper()) { m ->
                                                imageUrl = m.data.getString("src") ?: m.data.getString("url") ?: hit.extra
                                                true
                                            }.obtainMessage()
                                            wv.requestImageRef(msg)
                                            true
                                        }
                                        else -> false
                                    }
                                }
                            }
                            loadUrl(req.url)
                            web = this
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    onRelease = { it.stopLoading(); it.destroy() },
                )
            }
        }

        if (req.mode == WebRequest.Mode.LYRICS) {
            val context = androidx.compose.ui.platform.LocalContext.current
            AccentButton("Usar texto copiado como letra", Modifier.fillMaxWidth().padding(12.dp), Md.ContentPaste) {
                val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
                val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                if (text.isNullOrBlank() || text.length < 20) {
                    actions.feedback("Primero selecciona y copia la letra en la página", Md.ContentPaste)
                } else if (song != null) scope.launch {
                    c.lyrics.save(song, text)
                    actions.feedback("Letra guardada", Md.Lyrics)
                    onClose()
                }
            }
        }
    }

    imageUrl?.let { url ->
        AlertDialog(
            onDismissRequest = { if (!saving) imageUrl = null },
            containerColor = Palette.Surface,
            title = { Text(if (req.mode == WebRequest.Mode.ARTIST) "¿Usar como imagen del artista?" else "¿Usar como portada?") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (url.startsWith("http")) {
                        AsyncImage(url, null, Modifier.size(180.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                    }
                    Text(
                        when {
                            song == null -> "Se usará como foto de ${req.artist}."
                            req.songs.size > 1 -> "Se aplicará a las ${req.songs.size} canciones de \"${song.displayAlbum}\"."
                            else -> "Se aplicará a \"${song.title}\"."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (saving) LinearProgressIndicator(Modifier.fillMaxWidth().heightIn(max = 4.dp), color = Palette.Accent)
                }
            },
            confirmButton = {
                TextButton(enabled = !saving, onClick = {
                    saving = true
                    scope.launch {
                        val bytes = Http.bytes(url)
                        val res = bytes?.let {
                            if (req.mode == WebRequest.Mode.ARTIST) c.artistImages.setFromBytes(req.artist.orEmpty(), it)
                            else c.covers.applyBytes(it, req.songs, "web_${song?.id}", minPx = 120)
                        }
                        saving = false
                        imageUrl = null
                        when {
                            res == null -> actions.feedback("No se pudo usar esa imagen", Md.Error)
                            res < 500 -> { actions.feedback("Imagen aplicada (${res} px: abre la imagen en grande para más calidad)", Md.Image); onClose() }
                            else -> { actions.feedback("Imagen aplicada · ${res} px", Md.Image); onClose() }
                        }
                    }
                }) { Text(if (req.mode == WebRequest.Mode.ARTIST) "Usar imagen" else "Usar como portada", color = Palette.Accent) }
            },
            dismissButton = { TextButton(enabled = !saving, onClick = { imageUrl = null }) { Text("Cancelar") } },
        )
    }
    Spacer(Modifier.height(0.dp))
}
