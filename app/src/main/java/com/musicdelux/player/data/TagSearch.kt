package com.musicdelux.player.data

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.net.URLEncoder

/** Etiquetas completas encontradas en línea para una canción. */
data class TagMatch(
    val source: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val year: Int,
    val track: Int,
    val durationMs: Long,
    val thumbUrl: String,
    val score: Float,
)

/**
 * Autocompletar etiquetas y reconocer canciones con nombres raros ("track01.mp3",
 * "VID-2021_final (1).mp3"): busca por título/artista o por el nombre del archivo en iTunes y Deezer
 * y ordena los resultados por parecido y por duración (la duración casi no miente).
 */
object TagSearch {

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** Limpia el nombre del archivo para usarlo como búsqueda. */
    fun queryFromFile(path: String): String {
        val name = path.substringAfterLast('/').substringBeforeLast('.')
        return name
            .replace(Regex("""[_]+"""), " ")
            .replace(Regex("""[\[(][^\])]*[\])]"""), " ") // (Official Video), [320kbps]…
            .replace(Regex("""(?i)\b(official|video|audio|lyrics?|letra|hd|hq|4k|mp3|320kbps|kbps|remaster(ed)?|vid|aud|copy|final)\b"""), " ")
            .replace(Regex("""(?i)\b(vid|img|aud|rec)[-_ ]?\d{6,}"""), " ")
            .replace(Regex("""^\s*\d{1,3}\s*[-.)]\s*"""), " ") // "01 - "
            .replace(Regex("""\s+-\s+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun known(v: String?) = !v.isNullOrBlank() && v != "<unknown>"

    /** La búsqueda que más sentido tiene para esta canción. */
    fun defaultQuery(song: Song): String {
        val fromFile = queryFromFile(song.path)
        val titleLooksReal = known(song.title) && !song.title.equals(song.path.substringAfterLast('/').substringBeforeLast('.'), true)
        return when {
            known(song.artist) && titleLooksReal -> "${song.artist} ${song.title}"
            titleLooksReal -> song.title
            else -> fromFile
        }
    }

    suspend fun search(query: String, song: Song): List<TagMatch> = coroutineScope {
        val q = query.trim().ifEmpty { return@coroutineScope emptyList() }
        val all = listOf(async { itunes(q) }, async { deezer(q) }).awaitAll().flatten()
        val wantTitle = if (known(song.title)) song.title else queryFromFile(song.path)
        all.map { m ->
            val text = CoverSearch.similarity(q, "${m.artist} ${m.title}").coerceAtLeast(CoverSearch.similarity(wantTitle, m.title))
            val diff = if (song.duration > 0 && m.durationMs > 0) kotlin.math.abs(song.duration - m.durationMs) / 1000f else 30f
            val dur = when {
                diff <= 3 -> 1f
                diff <= 8 -> 0.7f
                diff <= 20 -> 0.35f
                else -> 0f
            }
            m.copy(score = text * 0.6f + dur * 0.4f)
        }
            .sortedByDescending { it.score }
            .distinctBy { CoverSearch.norm(it.artist) + "|" + CoverSearch.norm(it.title) + "|" + CoverSearch.norm(it.album) }
            .take(12)
    }

    private suspend fun itunes(q: String): List<TagMatch> {
        val o = Http.json("https://itunes.apple.com/search?media=music&entity=song&limit=15&term=${enc(q)}") ?: return emptyList()
        val arr = o.optJSONArray("results") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val r = arr.getJSONObject(i)
            TagMatch(
                source = "iTunes",
                title = r.optString("trackName"),
                artist = r.optString("artistName"),
                album = r.optString("collectionName"),
                genre = r.optString("primaryGenreName"),
                year = r.optString("releaseDate").take(4).toIntOrNull() ?: 0,
                track = r.optInt("trackNumber"),
                durationMs = r.optLong("trackTimeMillis"),
                thumbUrl = r.optString("artworkUrl100"),
                score = 0f,
            )
        }
    }

    private suspend fun deezer(q: String): List<TagMatch> {
        val o = Http.json("https://api.deezer.com/search?limit=15&q=${enc(q)}") ?: return emptyList()
        val arr = o.optJSONArray("data") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val r = arr.getJSONObject(i)
            val al = r.optJSONObject("album")
            TagMatch(
                source = "Deezer",
                title = r.optString("title"),
                artist = r.optJSONObject("artist")?.optString("name").orEmpty(),
                album = al?.optString("title").orEmpty(),
                genre = "",
                year = 0,
                track = 0,
                durationMs = r.optLong("duration") * 1000,
                thumbUrl = al?.optString("cover_small").orEmpty(),
                score = 0f,
            )
        }
    }
}
