package com.musicdelux.player.data

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.musicdelux.player.data.db.AppDatabase
import com.musicdelux.player.data.db.FavoriteEntity
import com.musicdelux.player.data.db.SongEditEntity
import com.musicdelux.player.data.db.PlayEventEntity
import com.musicdelux.player.data.db.PlayStatEntity
import com.musicdelux.player.data.db.PlaylistEntity
import com.musicdelux.player.data.db.PlaylistSongEntity
import com.musicdelux.player.data.db.SmartPlaylistEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Calendar
import java.util.Locale
import kotlin.random.Random

class MusicRepository(
    private val context: Context,
    db: AppDatabase,
    private val prefs: Prefs,
    private val scope: CoroutineScope,
) {
    private val dao = db.dao()
    private val collator = Collator.getInstance(Locale("es")).apply { strength = Collator.PRIMARY }

    /** Canciones tal como vienen de MediaStore. */
    private var rawSongs: List<Song> = emptyList()
    /** Ediciones del usuario (etiquetas y portadas), aplicadas encima de MediaStore. */
    private var edits: Map<Long, SongEditEntity> = emptyMap()
    private val allSongs = MutableStateFlow<List<Song>>(emptyList())
    private val _byId = MutableStateFlow<Map<Long, Song>>(emptyMap())
    val songsById: StateFlow<Map<Long, Song>> = _byId.asStateFlow()
    private val recomputeMutex = Mutex()
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()
    private val _hasScanned = MutableStateFlow(false)
    val hasScanned: StateFlow<Boolean> = _hasScanned.asStateFlow()
    private val scanMutex = Mutex()

    private val byId: StateFlow<Map<Long, Song>> get() = _byId

    init {
        scope.launch {
            dao.edits().collect { list ->
                edits = list.associateBy { it.songId }
                recompute()
            }
        }
    }

    private suspend fun recompute() = recomputeMutex.withLock {
        val raw = rawSongs
        val e = edits
        val list = withContext(Dispatchers.Default) {
            if (e.isEmpty()) raw else {
                val albumIds = raw.associate { it.album.lowercase() to it.albumId }
                raw.map { s -> e[s.id]?.let { s.withEdit(it, albumIds) } ?: s }
            }
        }
        _byId.value = list.associateBy { it.id }
        allSongs.value = list
    }

    /** Canciones visibles (sin carpetas ocultas), ordenadas por título. */
    val songs: StateFlow<List<Song>> = combine(allSongs, prefs.hiddenFolders) { s, hidden ->
        s.filter { it.folderPath !in hidden }.sortedWith { a, b -> collator.compare(a.title, b.title) }
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, emptyList())

    val albums: StateFlow<List<Album>> = songs.map { list ->
        list.groupBy { it.albumId }.map { (id, s) ->
            val sorted = s.sortedWith(compareBy<Song> { it.track }.thenBy { it.title })
            Album(id, sorted.first().displayAlbum, mostCommon(sorted.map { it.displayArtist }), sorted)
        }.sortedWith { a, b -> collator.compare(a.title, b.title) }
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, emptyList())

    val artists: StateFlow<List<Artist>> = songs.map { list ->
        list.groupBy { it.displayArtist }.map { (name, s) ->
            Artist(name, s, s.map { it.albumId }.distinct().size)
        }.sortedWith { a, b -> collator.compare(a.name, b.name) }
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, emptyList())

    val genres: StateFlow<List<Genre>> = songs.map { list ->
        list.groupBy { it.genre ?: "Sin género" }.map { (name, s) -> Genre(name, s) }
            .sortedWith { a, b -> collator.compare(a.name, b.name) }
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Todas las carpetas (incluidas las ocultas; la UI decide qué mostrar). */
    val folders: StateFlow<List<Folder>> = allSongs.map { list ->
        list.groupBy { it.folderPath }.map { (path, s) ->
            Folder(path, s.first().folderName, s.sortedWith { a, b -> collator.compare(a.title, b.title) })
        }.sortedWith { a, b -> collator.compare(a.name, b.name) }
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, emptyList())

    val favoriteIds: StateFlow<Set<Long>> = dao.favorites().map { it.toSet() }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    val favorites: StateFlow<List<Song>> = combine(dao.favorites(), byId) { ids, m -> ids.mapNotNull { m[it] } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val recentlyAdded: StateFlow<List<Song>> = songs.map { list -> list.sortedByDescending { it.dateAdded }.take(100) }
        .flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val stats = dao.stats().stateIn(scope, SharingStarted.Eagerly, emptyList())
    private val statsById: StateFlow<Map<Long, PlayStatEntity>> = stats.map { l -> l.associateBy { it.songId } }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    // ---------- Listas inteligentes con reglas ----------

    val rulePlaylists: StateFlow<List<RulePlaylist>> =
        combine(dao.smartPlaylists(), songs, statsById, favoriteIds) { defs, list, st, favs ->
            defs.map { d ->
                val rules = RuleCodec.decode(d.rules)
                val sort = RuleSort.of(d.sortBy)
                RulePlaylist(d.id, d.name, rules, d.matchAll, sort, d.maxSongs,
                    RuleEngine.evaluate(list, rules, d.matchAll, sort, d.maxSongs, st, favs))
            }
        }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Vista previa en el editor (sin guardar). */
    fun previewRules(rules: List<Rule>, matchAll: Boolean, sort: RuleSort, limit: Int): List<Song> =
        RuleEngine.evaluate(songs.value, rules, matchAll, sort, limit, statsById.value, favoriteIds.value)

    suspend fun saveRulePlaylist(id: Long?, name: String, rules: List<Rule>, matchAll: Boolean, sort: RuleSort, limit: Int): Long {
        val existing = id?.let { i -> dao.allSmartPlaylists().firstOrNull { it.id == i } }
        return dao.upsertSmartPlaylist(
            SmartPlaylistEntity(
                id = id ?: 0, name = name.trim(), rules = RuleCodec.encode(rules), matchAll = matchAll,
                sortBy = sort.key, maxSongs = limit, createdAt = existing?.createdAt ?: System.currentTimeMillis(),
            )
        ).let { if (id != null && id > 0) id else it }
    }

    fun deleteRulePlaylist(id: Long) {
        scope.launch { dao.deleteSmartPlaylist(id) }
    }

    // ---------- Duplicados ----------

    /** Grupos de canciones que parecen la misma (mismo título y artista, duración parecida). */
    fun duplicateGroups(): List<List<Song>> {
        val marks = Regex("""\p{Mn}+""")
        val brackets = Regex("""\(.*?\)|\[.*?]""")
        fun key(t: String) = marks.replace(java.text.Normalizer.normalize(t.lowercase(), java.text.Normalizer.Form.NFD), "")
            .replace(brackets, "").replace(Regex("[^a-z0-9]"), "")
        return allSongs.value.groupBy { key(it.title) + "|" + key(it.displayArtist) }.values
            .flatMap { group ->
                // Separa por duración (±3 s) para no juntar versiones distintas.
                val out = ArrayList<MutableList<Song>>()
                group.sortedBy { it.duration }.forEach { s ->
                    val last = out.lastOrNull()
                    if (last != null && s.duration - last.last().duration <= 3000) last += s else out += mutableListOf(s)
                }
                out
            }
            .filter { it.size > 1 }
            .sortedBy { it.first().title.lowercase() }
    }

    // ---------- Tu año en música ----------

    suspend fun yearInMusic(year: Int): YearStats = withContext(Dispatchers.Default) {
        val cal = Calendar.getInstance().apply { clear(); set(year, 0, 1) }
        val from = cal.timeInMillis
        cal.add(Calendar.YEAR, 1)
        val events = dao.eventsBetween(from, cal.timeInMillis)
        val first = dao.firstEventTime()
        val firstYear = first?.let { Calendar.getInstance().apply { timeInMillis = it }.get(Calendar.YEAR) }
        val nowYear = Calendar.getInstance().get(Calendar.YEAR)
        val years = if (firstYear == null) listOf(nowYear) else (firstYear..nowYear).toList()
        buildYearStats(year, events, byId.value, years)
    }


    val recentlyPlayed: StateFlow<List<Song>> = combine(stats, byId) { st, m ->
        st.sortedByDescending { it.lastPlayed }.take(100).mapNotNull { m[it.songId] }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val mostPlayed: StateFlow<List<Song>> = combine(stats, byId) { st, m ->
        st.filter { it.playCount > 0 }.sortedByDescending { it.playCount }.take(100).mapNotNull { m[it.songId] }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    val playCounts: StateFlow<Map<Long, Int>> = stats.map { st -> st.associate { it.songId to it.playCount } }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    val playlists: StateFlow<List<Playlist>> = combine(dao.playlists(), dao.playlistSongs(), byId) { ps, items, m ->
        val grouped = items.groupBy { it.playlistId }
        ps.map { p -> Playlist(p.id, p.name, grouped[p.id].orEmpty().mapNotNull { m[it.songId] }) }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    // ---------- Inicio: rankings y recomendaciones ----------

    private fun monthStart(): Long = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private val monthPlays = dao.playsSince(monthStart()).stateIn(scope, SharingStarted.Eagerly, emptyList())

    val topThisMonth: StateFlow<List<Song>> = combine(monthPlays, byId) { l, m -> l.take(50).mapNotNull { m[it.songId] } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val monthStats: StateFlow<MonthStats> = combine(monthPlays, byId) { l, m ->
        MonthStats(l.sumOf { it.plays }, l.sumOf { (m[it.songId]?.duration ?: 0L) * it.plays } / 60_000)
    }.stateIn(scope, SharingStarted.Eagerly, MonthStats())

    /** Artistas más escuchados de todos los tiempos, con su número de reproducciones. */
    val topArtists: StateFlow<List<Pair<Artist, Int>>> = combine(artists, playCounts) { arts, counts ->
        arts.map { a -> a to a.songs.sumOf { counts[it.id] ?: 0 } }
            .filter { it.second > 0 }.sortedByDescending { it.second }.take(15)
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, emptyList())

    val homeFeed: StateFlow<HomeFeed> = combine(songs, stats, favoriteIds) { list, st, favs ->
        buildHomeFeed(list, st, favs)
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, HomeFeed())

    private fun buildHomeFeed(songs: List<Song>, stats: List<PlayStatEntity>, favs: Set<Long>): HomeFeed {
        if (songs.isEmpty()) return HomeFeed()
        val cal = Calendar.getInstance()
        // Semilla diaria: las recomendaciones cambian cada día, no en cada reproducción.
        val rnd = Random(cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR))
        val counts = stats.associate { it.songId to it.playCount }

        val artistScore = HashMap<String, Double>()
        val genreScore = HashMap<String, Double>()
        for (s in songs) {
            val w = (counts[s.id] ?: 0) + if (s.id in favs) 5 else 0
            if (w > 0) {
                artistScore.merge(s.displayArtist, w.toDouble(), Double::plus)
                if (s.genre != null) genreScore.merge(s.genre, w.toDouble(), Double::plus)
            }
        }
        val maxA = artistScore.values.maxOrNull() ?: 1.0
        val maxG = genreScore.values.maxOrNull() ?: 1.0
        val recentIds = stats.sortedByDescending { it.lastPlayed }.take(25).map { it.songId }.toSet()

        val scores = songs.associate { s ->
            s.id to (0.55 * ((artistScore[s.displayArtist] ?: 0.0) / maxA) +
                0.35 * ((s.genre?.let { genreScore[it] } ?: 0.0) / maxG) +
                0.45 * rnd.nextDouble() +
                (if (counts[s.id] == null) 0.12 else 0.0))
        }
        val recommended = songs.filter { it.id !in recentIds }.sortedByDescending { scores[it.id] }.take(30)

        // Mixes: por tus artistas favoritos + canciones del mismo género; y por géneros favoritos.
        val byArtist = songs.groupBy { it.displayArtist }
        val seedArtists = (if (artistScore.isNotEmpty()) artistScore.entries.sortedByDescending { it.value }.map { it.key }
        else byArtist.entries.sortedByDescending { it.value.size }.map { it.key })
            .filter { (byArtist[it]?.size ?: 0) >= 2 }.take(6)
        val mixes = ArrayList<Mix>()
        for (artist in seedArtists) {
            val own = byArtist[artist].orEmpty().shuffled(rnd).take(15)
            val mainGenre = own.mapNotNull { it.genre }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            val similar = if (mainGenre == null) emptyList()
            else songs.filter { it.genre == mainGenre && it.displayArtist != artist }.shuffled(rnd).take(15)
            val mix = (own + similar).shuffled(rnd)
            if (mix.size < 4) continue
            val others = similar.map { it.displayArtist }.distinct().take(2)
            mixes += Mix("Mix de $artist", (listOf(artist) + others).joinToString(", ") + if (others.isNotEmpty()) " y más" else "", mix)
        }
        val topGenres = (if (genreScore.isNotEmpty()) genreScore.entries.sortedByDescending { it.value }.map { it.key }
        else songs.mapNotNull { it.genre }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }).take(3)
        for (g in topGenres) {
            val mix = songs.filter { it.genre == g }.shuffled(rnd).take(30)
            if (mix.size >= 4) mixes += Mix("Mix $g", mix.map { it.displayArtist }.distinct().take(3).joinToString(", "), mix)
        }

        val monthAgo = System.currentTimeMillis() - 30L * 24 * 3600 * 1000
        val byIdLocal = songs.associateBy { it.id }
        val rediscover = stats.filter { it.lastPlayed < monthAgo && it.playCount >= 2 }
            .sortedByDescending { it.playCount }.mapNotNull { byIdLocal[it.songId] }.take(20)
        val unplayed = songs.filter { it.id !in counts }.shuffled(rnd).take(20)

        return HomeFeed(recommended, mixes, rediscover, unplayed)
    }

    fun song(id: Long): Song? = byId.value[id]

    /** Reproducciones desde [from], en vivo. */
    fun eventsSince(from: Long) = dao.eventsSinceFlow(from)

    /** Todas las canciones (incluidas las de carpetas ocultas). */
    fun allSongsNow(): List<Song> = allSongs.value

    // ---------- Edición de etiquetas y portada ----------

    suspend fun editOf(songId: Long): SongEditEntity? = dao.edit(songId)

    suspend fun saveTags(songId: Long, title: String, artist: String, album: String, genre: String, year: Int?, track: Int?) {
        val original = rawSongs.firstOrNull { it.id == songId }
        val prev = dao.edit(songId)
        fun diff(new: String, old: String?) = new.trim().takeIf { it.isNotEmpty() && it != old }
        dao.upsertEdit(
            SongEditEntity(
                songId = songId,
                title = diff(title, original?.title),
                artist = diff(artist, original?.artist),
                album = diff(album, original?.album),
                genre = diff(genre, original?.genre),
                year = year?.takeIf { it != original?.year },
                track = track?.takeIf { it != original?.track },
                coverPath = prev?.coverPath,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    /** Copia la imagen elegida a la app y la usa como portada de la canción. */
    suspend fun setCustomCover(songId: Long, image: android.net.Uri): Boolean {
        val file = withContext(Dispatchers.IO) { CoverStore.save(context, songId, image) } ?: return false
        setCoverFile(listOf(songId), file)
        return true
    }

    /**
     * Usa [file] como portada de varias canciones (p. ej. todo un álbum comparte un solo archivo).
     * Las portadas anteriores se borran solo si ya ninguna canción las usa.
     */
    suspend fun setCoverFile(songIds: List<Long>, file: java.io.File) {
        val now = System.currentTimeMillis()
        val old = HashSet<String>()
        for (id in songIds) {
            val prev = dao.edit(id)
            prev?.coverPath?.takeIf { it != file.absolutePath }?.let(old::add)
            dao.upsertEdit((prev ?: SongEditEntity(songId = id, updatedAt = 0)).copy(coverPath = file.absolutePath, updatedAt = now))
        }
        old.forEach { releaseCover(it) }
    }

    private suspend fun releaseCover(path: String) {
        if (dao.coverRefs(path) == 0) withContext(Dispatchers.IO) { java.io.File(path).delete() }
    }

    suspend fun removeCustomCover(songId: Long) {
        val prev = dao.edit(songId) ?: return
        dao.upsertEdit(prev.copy(coverPath = null, updatedAt = System.currentTimeMillis()))
        prev.coverPath?.let { releaseCover(it) }
    }

    suspend fun resetTags(songId: Long) {
        val prev = dao.edit(songId) ?: return
        if (prev.coverPath != null) dao.upsertEdit(SongEditEntity(songId = songId, coverPath = prev.coverPath, updatedAt = System.currentTimeMillis()))
        else dao.deleteEdit(songId)
    }

    fun originalOf(songId: Long): Song? = rawSongs.firstOrNull { it.id == songId }

    fun smartList(list: SmartList): StateFlow<List<Song>> = when (list) {
        SmartList.FAVORITES -> favorites
        SmartList.RECENTLY_ADDED -> recentlyAdded
        SmartList.RECENTLY_PLAYED -> recentlyPlayed
        SmartList.MOST_PLAYED -> mostPlayed
    }

    // ---------- Escaneo ----------

    suspend fun scan() = scanMutex.withLock {
        _isScanning.value = true
        try {
            val list = withContext(Dispatchers.IO) {
                runCatching { MediaScanner.scan(context, prefs.minDurationSec.value) }.getOrDefault(emptyList())
            }
            rawSongs = list
            recompute()
        } finally {
            _isScanning.value = false
            _hasScanned.value = true
        }
    }

    fun rescan() {
        scope.launch { scan() }
    }

    private var observerRegistered = false
    private var pendingRescan: Job? = null

    /** Vuelve a escanear (con retardo) cuando cambian los archivos de audio del teléfono. */
    fun watchMediaStore() {
        if (observerRegistered) return
        observerRegistered = true
        context.contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true,
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    pendingRescan?.cancel()
                    pendingRescan = scope.launch { delay(2500); scan() }
                }
            }
        )
    }

    // ---------- Favoritos / historial ----------

    fun toggleFavorite(songId: Long) {
        scope.launch {
            if (songId in favoriteIds.value) dao.removeFavorite(songId)
            else dao.addFavorite(FavoriteEntity(songId, System.currentTimeMillis()))
        }
    }

    /** Alterna favorito y devuelve el nuevo estado (consulta directa a la base de datos). */
    suspend fun toggleFavoriteNow(songId: Long): Boolean {
        val fav = dao.isFavorite(songId) > 0
        if (fav) dao.removeFavorite(songId) else dao.addFavorite(FavoriteEntity(songId, System.currentTimeMillis()))
        return !fav
    }

    fun recordPlay(songId: Long) {
        scope.launch {
            val prev = dao.stat(songId)
            val now = System.currentTimeMillis()
            dao.upsertStat(PlayStatEntity(songId, (prev?.playCount ?: 0) + 1, now))
            dao.insertEvent(PlayEventEntity(songId = songId, playedAt = now))
        }
    }

    /** Tiempo real escuchado (lo envía el servicio de reproducción mientras suena). */
    fun addListened(songId: Long, ms: Long) {
        if (ms <= 0) return
        scope.launch { dao.addListened(songId, ms) }
    }

    fun clearHistory() {
        scope.launch { dao.clearStats(); dao.clearEvents() }
    }

    // ---------- Listas ----------

    suspend fun createPlaylist(name: String, initial: List<Song> = emptyList()): Long {
        val id = dao.insertPlaylist(PlaylistEntity(name = name.trim(), createdAt = System.currentTimeMillis()))
        if (initial.isNotEmpty()) addToPlaylist(id, initial)
        return id
    }

    suspend fun addToPlaylist(playlistId: Long, songs: List<Song>) {
        var pos = dao.maxPosition(playlistId)
        val now = System.currentTimeMillis()
        dao.addToPlaylist(songs.map { PlaylistSongEntity(playlistId, it.id, ++pos, now) })
    }

    fun removeFromPlaylist(playlistId: Long, songId: Long) {
        scope.launch { dao.removeFromPlaylist(playlistId, songId) }
    }

    fun renamePlaylist(id: Long, name: String) {
        scope.launch { dao.renamePlaylist(id, name.trim()) }
    }

    fun deletePlaylist(id: Long) {
        scope.launch { dao.clearPlaylist(id); dao.deletePlaylist(id) }
    }

    fun movePlaylistSong(playlistId: Long, from: Int, to: Int) {
        scope.launch {
            val items = dao.playlistItems(playlistId).toMutableList()
            if (from !in items.indices || to !in items.indices) return@launch
            items.add(to, items.removeAt(from))
            dao.upsertPlaylistItems(items.mapIndexed { i, e -> e.copy(position = i) })
        }
    }

    private fun mostCommon(values: List<String>): String =
        values.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: ""
}
