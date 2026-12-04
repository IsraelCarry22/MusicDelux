package com.musicdelux.player.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.musicdelux.player.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Busca versiones nuevas en las "Releases" de GitHub, descarga el APK y abre el instalador de Android.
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
        data class ReadyToInstall(val release: Release, val file: File) : State()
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

    fun download(release: Release) {
        if (job?.isActive == true) return
        job = scope.launch {
            _state.value = State.Downloading(release, 0f)
            _state.value = withContext(Dispatchers.IO) {
                try {
                    val dir = File(context.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
                    val file = File(dir, "MusicDelux-${release.version}.apk")
                    val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15_000; readTimeout = 30_000; instanceFollowRedirects = true
                        setRequestProperty("User-Agent", "MusicDelux-Updater")
                    }
                    val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.size
                    val digest = MessageDigest.getInstance("SHA-256")
                    conn.inputStream.use { input ->
                        file.outputStream().use { out ->
                            val buf = ByteArray(64 * 1024)
                            var read = 0L
                            var lastEmit = 0L
                            while (isActive) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n); digest.update(buf, 0, n)
                                read += n
                                if (total > 0 && read - lastEmit > 128 * 1024) {
                                    lastEmit = read
                                    _state.value = State.Downloading(release, read / total.toFloat())
                                }
                            }
                        }
                    }
                    val hash = digest.digest().joinToString("") { "%02x".format(it) }
                    if (release.sha256 != null && !release.sha256.equals(hash, ignoreCase = true)) {
                        file.delete()
                        return@withContext State.Error("El archivo descargado está dañado; inténtalo de nuevo")
                    }
                    State.ReadyToInstall(release, file)
                } catch (e: Exception) {
                    State.Error("No se pudo descargar la actualización")
                }
            }
        }
    }

    /** ¿Android permite que esta app instale APKs? (Ajustes → Instalar apps desconocidas). */
    fun canInstall(): Boolean = Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun installIntent(file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun reset() {
        _state.value = State.Idle
    }

    companion object {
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
