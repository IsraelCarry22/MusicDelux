package com.musicdelux.player.lyrics

import com.musicdelux.player.data.CoverSearch
import com.musicdelux.player.data.Http
import com.musicdelux.player.data.Song
import java.net.URLEncoder
import kotlin.math.abs

/**
 * Letras y traducciones en línea, gratis y sin cuentas:
 * - LRCLIB (lrclib.net): letras sincronizadas (.lrc) o simples.
 * - MyMemory: traducción automática (cupo diario limitado).
 */
object OnlineLyrics {
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** Texto LRC (o simple) de la canción, o null si no se encontró. */
    suspend fun find(song: Song): String? {
        val artist = song.displayArtist.takeUnless { it == "Artista desconocido" } ?: return null
        val sec = song.duration / 1000
        // 1) Coincidencia exacta por artista, título y duración.
        Http.json(
            "https://lrclib.net/api/get?artist_name=${enc(artist)}&track_name=${enc(song.title)}&duration=$sec" +
                (song.displayAlbum.takeUnless { it == "Álbum desconocido" }?.let { "&album_name=${enc(it)}" } ?: "")
        )?.let { o -> pick(o.optString("syncedLyrics"), o.optString("plainLyrics"))?.let { return it } }
        // 2) Búsqueda: el resultado con duración más parecida (±5 s) y mismo artista.
        val arr = Http.jsonArray("https://lrclib.net/api/search?q=${enc("$artist ${song.title}")}") ?: return null
        val best = (0 until arr.length()).map { arr.getJSONObject(it) }
            .filter { CoverSearch.similarity(it.optString("artistName"), artist) >= 0.5f }
            .filter { CoverSearch.similarity(it.optString("trackName"), song.title) >= 0.5f }
            .filter { sec <= 0 || abs(it.optDouble("duration", 0.0) - sec) <= 5 }
            .sortedByDescending { if (it.optString("syncedLyrics").isNotBlank()) 1 else 0 }
            .firstOrNull() ?: return null
        return pick(best.optString("syncedLyrics"), best.optString("plainLyrics"))
    }

    private fun pick(synced: String, plain: String): String? =
        synced.takeIf { it.isNotBlank() && it != "null" } ?: plain.takeIf { it.isNotBlank() && it != "null" }

    /** Traduce línea por línea (en bloques de ~450 caracteres) al idioma [target]. */
    suspend fun translate(lines: List<String>, target: String): List<String>? {
        val out = ArrayList<String>(lines.size)
        var i = 0
        while (i < lines.size) {
            val chunk = ArrayList<String>()
            var size = 0
            while (i < lines.size && (chunk.isEmpty() || size + lines[i].length < 450)) {
                chunk += lines[i]; size += lines[i].length + 1; i++
            }
            val translated = translateChunk(chunk, target) ?: return null
            out += translated
        }
        return out
    }

    private suspend fun translateChunk(chunk: List<String>, target: String): List<String>? {
        if (chunk.all { it.isBlank() }) return chunk.map { "" }
        val joined = chunk.joinToString("\n")
        val r = request(joined, target) ?: return null
        val parts = r.split("\n")
        if (parts.size == chunk.size) return parts.mapIndexed { k, t -> if (chunk[k].isBlank()) "" else t.trim() }
        // Si no conservó los saltos de línea, se traduce línea por línea.
        return chunk.map { if (it.isBlank()) "" else request(it, target)?.trim() ?: return null }
    }

    private suspend fun request(text: String, target: String): String? {
        val o = Http.json("https://api.mymemory.translated.net/get?q=${enc(text)}&langpair=autodetect|$target") ?: return null
        if (o.optBoolean("quotaFinished")) return null
        val t = o.optJSONObject("responseData")?.optString("translatedText") ?: return null
        if (t.startsWith("MYMEMORY WARNING", ignoreCase = true)) return null
        return android.text.Html.fromHtml(t, android.text.Html.FROM_HTML_MODE_LEGACY).toString()
    }
}
