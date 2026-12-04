package com.musicdelux.player.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/** Una foto de artista encontrada en línea (Deezer). */
data class ArtistCandidate(val name: String, val imageUrl: String, val thumbUrl: String, val fans: Int)

/**
 * Fotos de artistas elegidas por el usuario (galería, Deezer o navegador).
 * Se guardan dentro de la app; el nombre del artista es la clave.
 */
class ArtistImages(private val context: Context) {
    private val sp = context.getSharedPreferences("artist_images", Context.MODE_PRIVATE)
    private val dir get() = File(context.filesDir, "artists").apply { mkdirs() }

    private val _paths = MutableStateFlow(load())
    /** clave del artista → ruta de la imagen. */
    val paths: StateFlow<Map<String, String>> = _paths.asStateFlow()

    private fun load(): Map<String, String> =
        sp.all.mapNotNull { (k, v) -> (v as? String)?.takeIf { File(it).exists() }?.let { k to it } }.toMap()

    fun key(artist: String) = artist.trim().lowercase()

    fun pathOf(artist: String): String? = _paths.value[key(artist)]

    suspend fun setFromUri(artist: String, uri: Uri): Boolean {
        val bytes = withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
        } ?: return false
        return setFromBytes(artist, bytes) != null
    }

    /** Guarda la imagen (recortada a 1000 px de lado máx.). Devuelve su resolución o null. */
    suspend fun setFromBytes(artist: String, bytes: ByteArray, minPx: Int = 120): Int? = withContext(Dispatchers.IO) {
        val safe = key(artist).replace(Regex("[^a-z0-9]+"), "_").take(40)
        val (tmp, res) = CoverStore.saveBytes(context, "artist_$safe", bytes, maxPx = 1000, minPx = minPx) ?: return@withContext null
        val file = File(dir, tmp.name)
        if (!tmp.renameTo(file)) { tmp.copyTo(file, overwrite = true); tmp.delete() }
        val k = key(artist)
        _paths.value[k]?.let { old -> if (old != file.absolutePath) File(old).delete() }
        sp.edit().putString(k, file.absolutePath).apply()
        _paths.value = _paths.value + (k to file.absolutePath)
        res
    }

    fun remove(artist: String) {
        val k = key(artist)
        _paths.value[k]?.let { File(it).delete() }
        sp.edit().remove(k).apply()
        _paths.value = _paths.value - k
    }

    companion object {
        /** Busca fotos de artistas en Deezer (gratis, sin cuenta; 1000×1000). */
        suspend fun search(query: String): List<ArtistCandidate> {
            val q = query.trim().ifEmpty { return emptyList() }
            val o = Http.json("https://api.deezer.com/search/artist?limit=15&q=" + java.net.URLEncoder.encode(q, "UTF-8")) ?: return emptyList()
            val arr = o.optJSONArray("data") ?: return emptyList()
            return (0 until arr.length()).mapNotNull { i ->
                val r = arr.getJSONObject(i)
                val xl = r.optString("picture_xl").takeIf { it.startsWith("http") } ?: return@mapNotNull null
                // Deezer usa una imagen genérica cuando no tiene foto del artista: se descarta.
                if (xl.contains("/artist//")) return@mapNotNull null
                ArtistCandidate(r.optString("name"), xl, r.optString("picture_medium").ifBlank { xl }, r.optInt("nb_fan"))
            }
        }
    }
}
