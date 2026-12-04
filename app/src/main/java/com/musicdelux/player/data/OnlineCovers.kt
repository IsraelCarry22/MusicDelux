package com.musicdelux.player.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URLEncoder
import java.text.Normalizer

/** Una portada encontrada en línea. */
data class CoverCandidate(
    val source: String,      // "iTunes" o "Deezer"
    val imageUrl: String,    // alta resolución
    val thumbUrl: String,    // miniatura para la lista
    val sizeLabel: String,   // p. ej. "hasta 3000 px"
    val album: String,
    val artist: String,
    val track: String = "",  // nombre de la canción (búsquedas por canción)
    val score: Float = 0f,   // parecido con lo que se buscaba (0..1)
)

/**
 * Búsqueda de portadas en APIs gratuitas sin registro:
 * - iTunes Search API: portadas hasta 3000×3000.
 * - Deezer API: portadas de 1000×1000.
 */
object CoverSearch {

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** Texto normalizado para comparar ("Álbum (Deluxe)" → "album"). */
    fun norm(s: String): String {
        val noAccents = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        return noAccents
            .replace(Regex("[(\\[].*?[)\\]]"), " ")
            .replace(Regex("\\b(deluxe|edition|edicion|remaster(ed)?|expanded|version|bonus|single|ep|feat\\.?|ft\\.?)\\b"), " ")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
    }

    /** Parecido entre dos textos por palabras (0..1). */
    fun similarity(a: String, b: String): Float {
        val x = norm(a).split(' ').filter { it.isNotBlank() }.toSet()
        val y = norm(b).split(' ').filter { it.isNotBlank() }.toSet()
        if (x.isEmpty() || y.isEmpty()) return 0f
        if (norm(a) == norm(b)) return 1f
        val common = (x intersect y).size.toFloat()
        // Si uno contiene todas las palabras del otro ("Wind" dentro de "Wind From The First Take") cuenta bastante.
        val contained = common / minOf(x.size, y.size)
        return maxOf(common / (x union y).size, if (contained == 1f) 0.75f else 0f)
    }

    /** Búsqueda libre (selector de portada): álbumes y canciones de iTunes y Deezer. */
    suspend fun search(query: String): List<CoverCandidate> = coroutineScope {
        val q = query.trim()
        if (q.isEmpty()) return@coroutineScope emptyList()
        val parts = listOf(
            async { itunes(q, "album") },
            async { deezer("https://api.deezer.com/search/album?limit=10&q=${enc(q)}", album = true) },
            async { itunes(q, "song") },
            async { deezer("https://api.deezer.com/search?limit=10&q=${enc(q)}", album = false) },
        ).awaitAll()
        // Intercala fuentes y quita repetidas.
        val seen = HashSet<String>()
        val out = ArrayList<CoverCandidate>()
        val max = parts.maxOf { it.size }
        for (i in 0 until max) for (p in parts) p.getOrNull(i)?.let { c ->
            if (seen.add(c.source + norm(c.album) + norm(c.artist))) out += c
        }
        out
    }

    /**
     * Búsqueda para arreglar automáticamente: devuelve la mejor coincidencia solo si el artista
     * y el álbum (o la canción) se parecen lo suficiente.
     */
    suspend fun bestMatch(artist: String, album: String?, title: String): CoverCandidate? = coroutineScope {
        val target = album ?: title
        val q = "$artist $target"
        val entity = if (album != null) "album" else "song"
        val results = listOf(
            async { itunes(q, entity) },
            async {
                if (album != null) deezer("https://api.deezer.com/search/album?limit=10&q=${enc("artist:\"$artist\" album:\"$album\"")}", album = true)
                else deezer("https://api.deezer.com/search?limit=10&q=${enc("artist:\"$artist\" track:\"$title\"")}", album = false)
            },
        ).awaitAll().flatten()
        results.map { c ->
            val a = similarity(artist, c.artist)
            val t = if (album != null) similarity(album, c.album) else similarity(title, c.track)
            c.copy(score = (a * 0.45f + t * 0.55f).let { if (a < 0.5f || t < 0.5f) it * 0.5f else it })
        }
            .filter { it.score >= 0.6f }
            // iTunes primero a igualdad (mayor resolución).
            .maxWithOrNull(compareBy<CoverCandidate> { it.score }.thenBy { if (it.source == "iTunes") 1 else 0 })
    }

    private suspend fun itunes(term: String, entity: String): List<CoverCandidate> {
        val o = Http.json("https://itunes.apple.com/search?media=music&entity=$entity&limit=10&term=${enc(term)}") ?: return emptyList()
        val arr = o.optJSONArray("results") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val r = arr.getJSONObject(i)
            val art = r.optString("artworkUrl100").takeIf { it.contains("100x100") } ?: return@mapNotNull null
            CoverCandidate(
                source = "iTunes",
                imageUrl = art.replace("100x100bb", "3000x3000bb").replace("100x100", "3000x3000"),
                thumbUrl = art.replace("100x100bb", "300x300bb"),
                sizeLabel = "hasta 3000 px",
                album = r.optString("collectionName"),
                artist = r.optString("artistName"),
                track = r.optString("trackName"),
            )
        }
    }

    private suspend fun deezer(url: String, album: Boolean): List<CoverCandidate> {
        val o = Http.json(url) ?: return emptyList()
        val arr = o.optJSONArray("data") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val r = arr.getJSONObject(i)
            val al = if (album) r else r.optJSONObject("album") ?: return@mapNotNull null
            val xl = al.optString("cover_xl").takeIf { it.startsWith("http") } ?: return@mapNotNull null
            CoverCandidate(
                source = "Deezer",
                imageUrl = xl,
                thumbUrl = al.optString("cover_medium").ifBlank { xl },
                sizeLabel = "1000 px",
                album = al.optString("title"),
                artist = r.optJSONObject("artist")?.optString("name").orEmpty(),
                track = if (album) "" else r.optString("title"),
            )
        }
    }
}

/**
 * "Arreglar portadas de todo".
 *
 * Al abrir la app NO se conecta a nada: pasado un rato revisa *localmente* qué álbumes no tienen
 * portada o la tienen en baja calidad y, si hay, deja un aviso en Ajustes ("Buscar ahora / Después").
 * La descarga solo empieza cuando el usuario la pide, y se omite al instante si no hay conexión.
 */
class CoverFixer(
    private val context: Context,
    private val repo: MusicRepository,
    private val prefs: Prefs,
    private val net: NetworkMonitor,
    private val scope: CoroutineScope,
) {
    /** Un grupo a arreglar: un álbum (o una canción suelta sin álbum). */
    data class Target(val key: String, val artist: String, val album: String?, val title: String, val songs: List<Song>, val resolution: Int)

    sealed class State {
        data object Idle : State()
        data class Notice(val count: Int) : State()
        data class Running(val done: Int, val total: Int, val fixed: Int) : State()
        data class Finished(val fixed: Int, val notFound: Int, val message: String? = null) : State()
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    /** Lo que se detectó en la última revisión local. */
    private var pending: List<Target> = emptyList()
    private var job: Job? = null

    private val store = context.getSharedPreferences("covers", Context.MODE_PRIVATE)
    /** Grupos ya buscados sin éxito: no se vuelven a contar en el aviso. */
    private fun notFound(): MutableSet<String> = store.getStringSet("not_found", emptySet())!!.toMutableSet()

    companion object {
        /** Portadas con el lado menor por debajo de esto se consideran de baja calidad. */
        const val LOW_RES = 500
    }

    /** Revisión local en segundo plano al abrir la app (sin red). */
    fun scheduleDetection() {
        scope.launch {
            repo.hasScanned.first { it }
            delay(20_000) // primero que la app arranque y suene la música
            if (!prefs.onlineCovers.value) return@launch
            if (System.currentTimeMillis() < prefs.coversNoticeSnoozeUntil) return@launch
            detect()
            if (pending.isNotEmpty() && _state.value is State.Idle) _state.value = State.Notice(pending.size)
        }
    }

    /** Agrupa por álbum y mide la portada de una canción de cada uno (resultado guardado en caché). */
    suspend fun detect(): Int = withContext(Dispatchers.IO) {
        val skip = notFound()
        val songs = repo.songs.value
        val groups = songs.groupBy { s ->
            if (s.album.isBlank() || s.album == "<unknown>") "s:${s.id}" else "a:${s.albumId}"
        }
        val out = ArrayList<Target>()
        val edit = store.edit()
        for ((key, list) in groups) {
            if (key in skip) continue
            val s = list.first()
            if (s.artist.isBlank() || s.artist == "<unknown>") continue // sin artista no se puede buscar bien
            val cacheKey = "r:${s.id}:${s.editVersion}"
            val res = store.getInt(cacheKey, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }
                ?: CoverStore.currentResolution(context, s).also { edit.putInt(cacheKey, it) }
            if (res < LOW_RES) {
                val album = s.album.takeUnless { key.startsWith("s:") }
                out += Target(key, s.displayArtist, album, s.title, list, res)
            }
        }
        edit.apply()
        pending = out
        out.size
    }

    fun snooze(days: Int = 7) {
        prefs.coversNoticeSnoozeUntil = System.currentTimeMillis() + days * 86_400_000L
        if (_state.value is State.Notice) _state.value = State.Idle
    }

    fun dismissResult() {
        if (_state.value is State.Finished) _state.value = State.Idle
    }

    fun cancel() {
        job?.cancel()
    }

    /** Busca y descarga portadas para todo lo detectado. */
    fun fixAll() {
        if (job?.isActive == true) return
        job = scope.launch {
            if (!net.coversAllowed(bulk = true)) {
                _state.value = State.Finished(0, 0, noNetworkMessage())
                return@launch
            }
            if (pending.isEmpty()) detect()
            val targets = pending
            if (targets.isEmpty()) {
                _state.value = State.Finished(0, 0, "Todas tus portadas ya están en buena calidad")
                return@launch
            }
            var fixed = 0
            var missing = 0
            val skip = notFound()
            _state.value = State.Running(0, targets.size, 0)
            for ((i, t) in targets.withIndex()) {
                if (!isActive) break
                if (!net.coversAllowed(bulk = true)) {
                    _state.value = State.Finished(fixed, missing, "Se detuvo: ${noNetworkMessage().lowercase()}")
                    store.edit().putStringSet("not_found", skip).apply()
                    pending = targets.drop(i)
                    return@launch
                }
                if (applyBest(t)) fixed++ else { missing++; skip += t.key }
                _state.value = State.Running(i + 1, targets.size, fixed)
            }
            store.edit().putStringSet("not_found", skip).apply()
            pending = emptyList()
            _state.value = State.Finished(fixed, missing)
        }
    }

    private fun noNetworkMessage() = when {
        !prefs.onlineCovers.value -> "Las portadas en línea están desactivadas"
        !net.online.value -> "Sin conexión a Internet"
        else -> "Esperando Wi‑Fi (puedes desactivar \"Solo con Wi‑Fi\")"
    }

    private suspend fun applyBest(t: Target): Boolean {
        val best = CoverSearch.bestMatch(t.artist, t.album, t.title) ?: return false
        return apply(best, t.songs, t.key, minBetterThan = t.resolution)
    }

    /**
     * Descarga [c] y la pone como portada de [songs]. Con [minBetterThan] solo se aplica si la
     * nueva es de mayor resolución que la actual.
     */
    suspend fun apply(c: CoverCandidate, songs: List<Song>, name: String, minBetterThan: Int = -1): Boolean {
        val bytes = Http.bytes(c.imageUrl) ?: c.thumbUrl.takeIf { it != c.imageUrl }?.let { Http.bytes(it) } ?: return false
        return applyBytes(bytes, songs, name, minBetterThan) != null
    }

    /** Guarda la imagen como portada de [songs]; devuelve su resolución o null si no se pudo. */
    suspend fun applyBytes(bytes: ByteArray, songs: List<Song>, name: String, minBetterThan: Int = -1, minPx: Int = 200): Int? {
        val safe = name.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val (file, res) = withContext(Dispatchers.IO) { CoverStore.saveBytes(context, "web_$safe", bytes, minPx = minPx) } ?: return null
        if (res <= minBetterThan) {
            withContext(Dispatchers.IO) { file.delete() }
            return null
        }
        repo.setCoverFile(songs.map { it.id }, file)
        return res
    }
}
