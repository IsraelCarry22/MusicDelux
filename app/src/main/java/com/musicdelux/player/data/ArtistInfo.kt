package com.musicdelux.player.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder

/** Biografía (Wikipedia) y artistas parecidos (Deezer) de un artista. */
data class ArtistInfo(
    val bio: String?,
    val bioSource: String?,
    val bioUrl: String?,
    val similar: List<SimilarArtist>,
    val fetchedAt: Long,
)

data class SimilarArtist(val name: String, val imageUrl: String, val fans: Int)

/**
 * Información de artistas desde APIs gratuitas sin cuenta. Se guarda en el teléfono: después de la
 * primera vez se ve sin conexión. (Last.fm daría más datos pero exige una clave de API.)
 */
class ArtistInfoRepository(private val context: Context) {
    private val dir get() = File(context.filesDir, "artist_info").apply { mkdirs() }
    private fun file(name: String) = File(dir, name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").take(60) + ".json")

    suspend fun cached(name: String): ArtistInfo? = withContext(Dispatchers.IO) {
        runCatching { parse(JSONObject(file(name).readText())) }.getOrNull()
    }

    /** Descarga y guarda. Devuelve null si no hubo conexión o no se encontró nada. */
    suspend fun fetch(name: String): ArtistInfo? = coroutineScope {
        val bio = async { wikipedia(name, "es") ?: wikipedia(name, "en") }
        val similar = async { related(name) }
        val (b, s) = bio.await() to similar.await()
        if (b == null && s == null) return@coroutineScope null
        val info = ArtistInfo(b?.first, b?.let { if (it.third == "es") "Wikipedia" else "Wikipedia (inglés)" }, b?.second, s.orEmpty(), System.currentTimeMillis())
        withContext(Dispatchers.IO) { runCatching { file(name).writeText(toJson(info).toString()) } }
        info
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** (extracto, url, idioma) del artículo que corresponde a un músico o banda. */
    private suspend fun wikipedia(name: String, lang: String): Triple<String, String, String>? {
        val words = if (lang == "es") "cantante OR banda OR músico OR rapero OR grupo" else "singer OR band OR musician OR rapper"
        val search = Http.json(
            "https://$lang.wikipedia.org/w/api.php?action=query&list=search&format=json&srlimit=5&srsearch=${enc("$name $words")}",
        ) ?: return null
        val hits = search.optJSONObject("query")?.optJSONArray("search") ?: return null
        val musicWords = Regex(
            "(?i)cantante|banda|grupo|músic|music|singer|band|rapper|rapero|compositor|songwriter|dj|productor|producer|artista|artist|duo|dúo",
        )
        for (i in 0 until hits.length()) {
            val title = hits.getJSONObject(i).optString("title")
            if (CoverSearch.similarity(name, title) < 0.6f) continue
            val sum = Http.json("https://$lang.wikipedia.org/api/rest_v1/page/summary/${enc(title.replace(' ', '_'))}") ?: continue
            if (sum.optString("type") == "disambiguation") continue
            val extract = sum.optString("extract").trim()
            val desc = sum.optString("description")
            if (extract.length < 40 || !(musicWords.containsMatchIn(desc) || musicWords.containsMatchIn(extract.take(300)))) continue
            val url = sum.optJSONObject("content_urls")?.optJSONObject("mobile")?.optString("page")
                ?: "https://$lang.wikipedia.org/wiki/${enc(title)}"
            return Triple(extract, url, lang)
        }
        return null
    }

    private suspend fun related(name: String): List<SimilarArtist>? {
        val o = Http.json("https://api.deezer.com/search/artist?limit=5&q=${enc(name)}") ?: return null
        val arr = o.optJSONArray("data") ?: return null
        val match = (0 until arr.length()).map { arr.getJSONObject(it) }
            .firstOrNull { CoverSearch.similarity(name, it.optString("name")) >= 0.9f } ?: return emptyList()
        val rel = Http.json("https://api.deezer.com/artist/${match.optLong("id")}/related?limit=20") ?: return null
        val data = rel.optJSONArray("data") ?: return emptyList()
        return (0 until data.length()).map { data.getJSONObject(it) }.map {
            val pic = it.optString("picture_medium")
            SimilarArtist(it.optString("name"), if (pic.contains("/artist//")) "" else pic, it.optInt("nb_fan"))
        }
    }

    private fun toJson(i: ArtistInfo) = JSONObject().apply {
        put("bio", i.bio); put("bioSource", i.bioSource); put("bioUrl", i.bioUrl); put("at", i.fetchedAt)
        put("similar", JSONArray().apply { i.similar.forEach { put(JSONObject().put("n", it.name).put("i", it.imageUrl).put("f", it.fans)) } })
    }

    private fun parse(o: JSONObject): ArtistInfo {
        val arr = o.optJSONArray("similar") ?: JSONArray()
        return ArtistInfo(
            o.optString("bio").takeIf { o.has("bio") && it.isNotBlank() && it != "null" },
            o.optString("bioSource").takeIf { it.isNotBlank() && it != "null" },
            o.optString("bioUrl").takeIf { it.isNotBlank() && it != "null" },
            (0 until arr.length()).map { arr.getJSONObject(it) }.map { SimilarArtist(it.optString("n"), it.optString("i"), it.optInt("f")) },
            o.optLong("at"),
        )
    }
}
