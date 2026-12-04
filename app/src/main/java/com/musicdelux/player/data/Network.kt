package com.musicdelux.player.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Estado de la red, sin esperas: Android avisa cuando cambia y aquí solo se lee un valor.
 * Si no hay conexión, todo lo "en línea" se omite al instante para no frenar la música.
 */
class NetworkMonitor(context: Context, private val prefs: Prefs) {
    private val cm = context.getSystemService(ConnectivityManager::class.java)

    private val _online = MutableStateFlow(false)
    val online: StateFlow<Boolean> = _online.asStateFlow()
    private val _unmetered = MutableStateFlow(false)
    /** Wi‑Fi o red sin límite de datos. */
    val unmetered: StateFlow<Boolean> = _unmetered.asStateFlow()

    init {
        read(cm?.getNetworkCapabilities(cm.activeNetwork))
        runCatching {
            cm?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = read(caps)
                override fun onLost(network: Network) = read(null)
            })
        }
    }

    private fun read(caps: NetworkCapabilities?) {
        _online.value = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        _unmetered.value = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    /**
     * ¿Se puede usar la red para portadas? Requiere conexión y la opción activada.
     * [bulk] = búsqueda masiva ("Arreglar portadas de todo"): respeta "Solo con Wi‑Fi".
     */
    fun coversAllowed(bulk: Boolean = false): Boolean =
        prefs.onlineCovers.value && _online.value && (!bulk || !prefs.coversWifiOnly.value || _unmetered.value)
}

/** Peticiones HTTP cortas (tiempos de espera bajos para no colgar nada). */
object Http {
    private const val UA = "MusicDelux/1.0 (Android; reproductor local)"

    /** Identificación para MusicBrainz, que pide un contacto en el User-Agent. */
    const val CONTACT_UA = "MusicDelux/0.9 ( https://github.com/IsraelCarry22/MusicDelux )"

    suspend fun json(url: String, ua: String = UA): JSONObject? = withContext(Dispatchers.IO) {
        runCatching {
            val c = open(url, ua)
            try {
                if (c.responseCode != 200) return@runCatching null
                JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            } finally {
                c.disconnect()
            }
        }.getOrNull()
    }

    suspend fun jsonArray(url: String): org.json.JSONArray? = withContext(Dispatchers.IO) {
        runCatching {
            val c = open(url)
            try {
                if (c.responseCode != 200) return@runCatching null
                org.json.JSONArray(c.inputStream.bufferedReader().use { it.readText() })
            } finally {
                c.disconnect()
            }
        }.getOrNull()
    }

    suspend fun bytes(url: String, maxBytes: Int = 12 * 1024 * 1024): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            if (url.startsWith("data:")) {
                val comma = url.indexOf(',')
                if (comma < 0 || !url.substring(0, comma).contains(";base64")) return@runCatching null
                return@runCatching android.util.Base64.decode(url.substring(comma + 1), android.util.Base64.DEFAULT)
            }
            val c = open(url)
            try {
                if (c.responseCode !in 200..299) return@runCatching null
                c.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        if (out.size() > maxBytes) return@runCatching null
                    }
                    out.toByteArray()
                }
            } finally {
                c.disconnect()
            }
        }.getOrNull()
    }

    private fun open(url: String, ua: String = UA) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 6_000; readTimeout = 12_000; instanceFollowRedirects = true
        setRequestProperty("User-Agent", ua)
    }
}
