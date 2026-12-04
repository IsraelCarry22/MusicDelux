package com.musicdelux.player.data

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import com.musicdelux.player.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Busca versiones nuevas en las "Releases" de GitHub y descarga el APK con el gestor de descargas de Android.
 * Es lo único de la app que usa Internet, y se puede desactivar en Ajustes.
 */
class Updater(private val context: Context, private val prefs: Prefs, private val scope: CoroutineScope, private val net: NetworkMonitor) {

    data class Release(
        val version: String,
        val name: String,
        val notes: String,
        val apkUrl: String,
        val size: Long,
        val sha256: String?,
        val pageUrl: String,
    ) {
        fun toJson(): String = JSONObject().put("v", version).put("n", name).put("b", notes).put("u", apkUrl)
            .put("s", size).put("h", sha256).put("p", pageUrl).toString()

        companion object {
            fun fromJson(s: String?): Release? = runCatching {
                val o = JSONObject(s ?: return null)
                Release(o.getString("v"), o.optString("n"), o.optString("b"), o.getString("u"), o.optLong("s"),
                    o.optString("h").takeIf { it.isNotBlank() && it != "null" }, o.optString("p"))
            }.getOrNull()
        }
    }

    sealed class State {
        data object Idle : State()
        data object Checking : State()
        data object UpToDate : State()
        data class Available(val release: Release) : State()
        data class Downloading(val release: Release, val progress: Float) : State()
        data class ReadyToInstall(val release: Release, val downloadId: Long) : State()
        data class Error(val message: String) : State()
    }

    val currentVersion: String = BuildConfig.VERSION_NAME

    private val _state = MutableStateFlow<State>(
        Release.fromJson(prefs.latestRelease)?.takeIf { isNewer(it.version, currentVersion) }?.let { State.Available(it) } ?: State.Idle
    )
    val state: StateFlow<State> = _state.asStateFlow()
    private var job: Job? = null

    /** Revisión automática al abrir la app (como mucho cada 12 h). Devuelve la versión nueva si la hay. */
    suspend fun autoCheck(): Release? {
        if (!prefs.autoUpdateCheck.value) return null
        if (!net.online.value) return null // sin red: ni lo intentamos
        if (System.currentTimeMillis() - prefs.lastUpdateCheck < 12 * 3600_000L) return null
        check()
        val s = _state.value
        return (s as? State.Available)?.release?.takeIf { it.version != prefs.skippedVersion }
    }

    suspend fun check() {
        if (_state.value is State.Downloading) return
        if (!net.online.value) {
            _state.value = State.Error("Sin conexión a Internet")
            return
        }
        _state.value = State.Checking
        _state.value = withContext(Dispatchers.IO) {
            try {
                val conn = (URL("https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000; readTimeout = 15_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "MusicDelux-Updater")
                }
                val code = conn.responseCode
                if (code == 404) return@withContext State.Error("Aún no hay versiones publicadas")
                if (code != 200) return@withContext State.Error("GitHub respondió $code")
                val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
                prefs.lastUpdateCheck = System.currentTimeMillis()
                val version = o.getString("tag_name").removePrefix("v")
                val assets = o.optJSONArray("assets")
                val apk = (0 until (assets?.length() ?: 0)).map { assets!!.getJSONObject(it) }
                    .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) }
                    ?: return@withContext State.Error("La versión $version no trae APK")
                val release = Release(
                    version = version,
                    name = o.optString("name").ifBlank { "Music Delux $version" },
                    notes = o.optString("body"),
                    apkUrl = apk.getString("browser_download_url"),
                    size = apk.optLong("size"),
                    sha256 = apk.optString("digest").takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"),
                    pageUrl = o.optString("html_url"),
                )
                prefs.latestRelease = release.toJson()
                if (isNewer(version, currentVersion)) State.Available(release) else State.UpToDate
            } catch (e: Exception) {
                State.Error("Sin conexión o GitHub no responde")
            }
        }
    }

    fun skip(release: Release) {
        prefs.skippedVersion = release.version
    }

    /**
     * Descarga con el gestor de descargas de Android (a la carpeta Descargas) y comprueba la huella
     * SHA-256. Así Music Delux no necesita el permiso "Instalar apps desconocidas": la instalación
     * la abre el propio sistema al tocar la notificación de descarga.
     */
    fun download(release: Release) {
        if (job?.isActive == true) return
        job = scope.launch {
            _state.value = State.Downloading(release, 0f)
            val dm = context.getSystemService(DownloadManager::class.java)
            _state.value = withContext(Dispatchers.IO) {
                try {
                    val name = "MusicDelux-${release.version}.apk"
                    val req = DownloadManager.Request(Uri.parse(release.apkUrl))
                        .setTitle("Music Delux ${release.version}")
                        .setDescription("Toca para instalar la actualización")
                        .setMimeType(APK_MIME)
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        .addRequestHeader("User-Agent", "MusicDelux-Updater")
                    if (Build.VERSION.SDK_INT >= 29) req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
                    else req.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, name)
                    val id = dm.enqueue(req)
                    while (true) {
                        if (!isActive) { dm.remove(id); return@withContext State.Available(release) }
                        val (status, done, total) = dm.query(DownloadManager.Query().setFilterById(id))?.use { cur ->
                            if (!cur.moveToFirst()) return@use null
                            Triple(
                                cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                                cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                                cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                            )
                        } ?: return@withContext State.Error("Se canceló la descarga")
                        when (status) {
                            DownloadManager.STATUS_SUCCESSFUL -> break
                            DownloadManager.STATUS_FAILED -> { dm.remove(id); return@withContext State.Error("No se pudo descargar la actualización") }
                        }
                        val t = total.takeIf { it > 0 } ?: release.size
                        if (t > 0) _state.value = State.Downloading(release, done / t.toFloat())
                        delay(400)
                    }
                    // Comprobar que el archivo es exactamente el publicado en GitHub.
                    if (release.sha256 != null) {
                        val digest = MessageDigest.getInstance("SHA-256")
                        dm.openDownloadedFile(id).use { pfd ->
                            java.io.FileInputStream(pfd.fileDescriptor).use { input ->
                                val buf = ByteArray(64 * 1024)
                                while (true) { val n = input.read(buf); if (n < 0) break; digest.update(buf, 0, n) }
                            }
                        }
                        val hash = digest.digest().joinToString("") { "%02x".format(it) }
                        if (!release.sha256.equals(hash, ignoreCase = true)) {
                            dm.remove(id)
                            return@withContext State.Error("El archivo descargado está dañado; inténtalo de nuevo")
                        }
                    }
                    State.ReadyToInstall(release, id)
                } catch (e: Exception) {
                    State.Error("No se pudo descargar la actualización")
                }
            }
        }
    }

    /**
     * Abre la lista de descargas del sistema: desde ahí (o desde la notificación de descarga)
     * Android instala la versión nueva.
     */
    fun openDownloads(): Intent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun reset() {
        _state.value = State.Idle
    }

    companion object {
        private const val APK_MIME = "application/vnd.android.package-archive"

        /** Compara versiones tipo "0.6.0" > "0.5.10". */
        fun isNewer(candidate: String, current: String): Boolean {
            fun parts(v: String) = v.removePrefix("v").split('.', '-').map { it.toIntOrNull() ?: 0 }
            val a = parts(candidate); val b = parts(current)
            for (i in 0 until maxOf(a.size, b.size)) {
                val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
                if (x != y) return x > y
            }
            return false
        }
    }
}
