package com.musicdelux.player.data

import android.content.Context
import android.net.Uri
import com.musicdelux.player.data.db.AppDatabase
import com.musicdelux.player.data.db.FavoriteEntity
import com.musicdelux.player.data.db.PlayEventEntity
import com.musicdelux.player.data.db.PlayStatEntity
import com.musicdelux.player.data.db.PlaylistEntity
import com.musicdelux.player.data.db.PlaylistSongEntity
import com.musicdelux.player.data.db.SmartPlaylistEntity
import com.musicdelux.player.data.db.SongEditEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Respaldo completo en un .zip: listas, favoritos, estadísticas, historial, etiquetas editadas,
 * portadas personalizadas, letras guardadas, listas inteligentes y ajustes (incluido el ecualizador).
 * Las canciones se identifican por su ruta (y, si cambió, por título + artista).
 */
class BackupManager(
    private val context: Context,
    db: AppDatabase,
    private val repo: MusicRepository,
    private val prefs: Prefs,
    private val artistImages: ArtistImages,
) {
    private val offsets get() = context.getSharedPreferences("lyrics_offset", Context.MODE_PRIVATE)
    private val dao = db.dao()
    private val lyricsDir get() = File(context.filesDir, "lyrics")
    private val coversDir get() = File(context.filesDir, "covers").apply { mkdirs() }

    data class Summary(val playlists: Int, val favorites: Int, val songsWithData: Int)

    private fun ref(s: Song) = JSONObject().put("p", s.path).put("t", s.title).put("a", s.artist).put("d", s.duration)

    suspend fun export(out: Uri): Summary = withContext(Dispatchers.IO) {
        val songs = repo.allSongsNow()
        val original = songs.associate { it.id to (repo.originalOf(it.id) ?: it) }
        val byId = original
        fun r(id: Long) = byId[id]?.let(::ref)
        val touched = HashSet<Long>()

        val json = JSONObject().put("app", "Music Delux").put("version", 1).put("createdAt", System.currentTimeMillis())

        json.put("prefs", JSONObject().apply {
            prefs.exportAll().forEach { (k, v) ->
                val (t, value) = when (v) {
                    is Boolean -> "b" to v
                    is Int -> "i" to v
                    is Long -> "l" to v
                    is Float -> "f" to v.toDouble()
                    is String -> "s" to v
                    is Set<*> -> "S" to JSONArray(v.toList())
                    else -> return@forEach
                }
                put(k, JSONObject().put("t", t).put("v", value))
            }
        })
        json.put("favorites", JSONArray().apply {
            dao.allFavorites().forEach { f -> r(f.songId)?.let { put(JSONObject().put("s", it).put("at", f.addedAt)); touched += f.songId } }
        })
        val items = dao.allPlaylistSongs().groupBy { it.playlistId }
        json.put("playlists", JSONArray().apply {
            dao.allPlaylists().forEach { p ->
                put(JSONObject().put("name", p.name).put("createdAt", p.createdAt).put("songs", JSONArray().apply {
                    items[p.id].orEmpty().forEach { i -> r(i.songId)?.let { put(it); touched += i.songId } }
                }))
            }
        })
        json.put("smart", JSONArray().apply {
            dao.allSmartPlaylists().forEach { p ->
                put(JSONObject().put("name", p.name).put("rules", p.rules).put("matchAll", p.matchAll)
                    .put("sortBy", p.sortBy).put("max", p.maxSongs).put("createdAt", p.createdAt))
            }
        })
        json.put("stats", JSONArray().apply {
            dao.allStats().forEach { st -> r(st.songId)?.let { put(JSONObject().put("s", it).put("c", st.playCount).put("l", st.lastPlayed)); touched += st.songId } }
        })
        json.put("events", JSONArray().apply {
            val refIndex = HashMap<Long, Int>()
            val refs = JSONArray()
            dao.allEvents().forEach { e ->
                val s = byId[e.songId] ?: return@forEach
                val idx = refIndex.getOrPut(e.songId) { refs.put(ref(s)); refs.length() - 1 }
                put(JSONArray().put(idx).put(e.playedAt).put(e.listenedMs))
            }
            json.put("eventSongs", refs)
        })

        ZipOutputStream(context.contentResolver.openOutputStream(out, "wt") ?: error("No se pudo crear el archivo")).use { zip ->
            val edits = JSONArray()
            dao.allEdits().forEach { e ->
                val s = byId[e.songId] ?: return@forEach
                touched += e.songId
                var cover: String? = null
                e.coverPath?.let { File(it) }?.takeIf { it.exists() }?.let { f ->
                    cover = "covers/${e.songId}.jpg"
                    zip.putNextEntry(ZipEntry(cover)); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
                }
                edits.put(JSONObject().put("s", ref(s)).put("title", e.title).put("artist", e.artist).put("album", e.album)
                    .put("genre", e.genre).put("year", e.year).put("track", e.track).put("cover", cover))
            }
            json.put("edits", edits)

            val lyrics = JSONArray()
            lyricsDir.listFiles()?.forEach { f ->
                val id = f.nameWithoutExtension.toLongOrNull() ?: return@forEach
                val s = byId[id] ?: return@forEach
                val name = "lyrics/$id.lrc"
                zip.putNextEntry(ZipEntry(name)); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
                lyrics.put(JSONObject().put("s", ref(s)).put("file", name))
                touched += id
            }
            json.put("lyrics", lyrics)

            // Ajuste de sincronización de letras por canción.
            json.put("lyricsOffsets", JSONArray().apply {
                offsets.all.forEach { (k, v) ->
                    val s = k.toLongOrNull()?.let { byId[it] } ?: return@forEach
                    (v as? Number)?.let { put(JSONObject().put("s", ref(s)).put("ms", it.toLong())) }
                }
            })

            // Fotos de artistas elegidas por el usuario.
            val artists = JSONArray()
            artistImages.paths.value.forEach { (name, path) ->
                val f = File(path).takeIf { it.exists() } ?: return@forEach
                val entry = "artists/${f.name}"
                zip.putNextEntry(ZipEntry(entry)); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
                artists.put(JSONObject().put("name", name).put("file", entry))
            }
            json.put("artists", artists)

            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(json.toString().toByteArray())
            zip.closeEntry()
        }
        Summary(json.getJSONArray("playlists").length(), json.getJSONArray("favorites").length(), touched.size)
    }

    suspend fun import(input: Uri): Summary = withContext(Dispatchers.IO) {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(context.contentResolver.openInputStream(input) ?: error("No se pudo abrir el archivo")).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (!e.isDirectory) files[e.name] = zip.readBytes()
            }
        }
        val json = JSONObject(files["backup.json"]?.decodeToString() ?: error("No es un respaldo de Music Delux"))

        // Resolver canciones de este teléfono.
        val songs = repo.allSongsNow().map { repo.originalOf(it.id) ?: it }
        val byPath = songs.associateBy { it.path }
        val byName = songs.groupBy { (it.title + "|" + it.artist).lowercase() }
        fun resolve(o: JSONObject?): Long? {
            if (o == null) return null
            byPath[o.optString("p")]?.let { return it.id }
            val cands = byName[(o.optString("t") + "|" + o.optString("a")).lowercase()] ?: return null
            val d = o.optLong("d")
            return (cands.minByOrNull { kotlin.math.abs(it.duration - d) })?.id
        }
        val touched = HashSet<Long>()

        // Ajustes
        json.optJSONObject("prefs")?.let { p ->
            val map = HashMap<String, Any?>()
            p.keys().forEach { k ->
                val o = p.getJSONObject(k)
                map[k] = when (o.optString("t")) {
                    "b" -> o.getBoolean("v")
                    "i" -> o.getInt("v")
                    "l" -> o.getLong("v")
                    "f" -> o.getDouble("v").toFloat()
                    "s" -> o.getString("v")
                    "S" -> o.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
                    else -> null
                }
            }
            prefs.importAll(map)
        }

        var favCount = 0
        json.optJSONArray("favorites")?.forEachObj { o ->
            val id = resolve(o.optJSONObject("s")) ?: return@forEachObj
            if (dao.isFavorite(id) == 0) dao.addFavorite(FavoriteEntity(id, o.optLong("at", System.currentTimeMillis())))
            favCount++; touched += id
        }

        val existing = dao.allPlaylists().associateBy { it.name.lowercase() }
        var plCount = 0
        json.optJSONArray("playlists")?.forEachObj { o ->
            val name = o.optString("name").ifBlank { return@forEachObj }
            val id = existing[name.lowercase()]?.id
                ?: dao.insertPlaylist(PlaylistEntity(name = name, createdAt = o.optLong("createdAt", System.currentTimeMillis())))
            var pos = dao.maxPosition(id)
            val ids = ArrayList<PlaylistSongEntity>()
            o.optJSONArray("songs")?.let { a ->
                for (i in 0 until a.length()) resolve(a.optJSONObject(i))?.let { sid ->
                    ids += PlaylistSongEntity(id, sid, ++pos, System.currentTimeMillis()); touched += sid
                }
            }
            dao.addToPlaylist(ids)
            plCount++
        }

        val smartNames = dao.allSmartPlaylists().map { it.name.lowercase() }.toSet()
        json.optJSONArray("smart")?.forEachObj { o ->
            val name = o.optString("name")
            if (name.isBlank() || name.lowercase() in smartNames) return@forEachObj
            dao.upsertSmartPlaylist(
                SmartPlaylistEntity(name = name, rules = o.optString("rules", "[]"), matchAll = o.optBoolean("matchAll", true),
                    sortBy = o.optString("sortBy", "title"), maxSongs = o.optInt("max", 0), createdAt = o.optLong("createdAt", System.currentTimeMillis()))
            )
        }

        json.optJSONArray("stats")?.forEachObj { o ->
            val id = resolve(o.optJSONObject("s")) ?: return@forEachObj
            val prev = dao.stat(id)
            dao.upsertStat(PlayStatEntity(id, maxOf(prev?.playCount ?: 0, o.optInt("c")), maxOf(prev?.lastPlayed ?: 0, o.optLong("l"))))
            touched += id
        }

        json.optJSONArray("eventSongs")?.let { refs ->
            val ids = (0 until refs.length()).map { resolve(refs.optJSONObject(it)) }
            val have = dao.allEvents().map { it.songId to it.playedAt }.toHashSet()
            val add = ArrayList<PlayEventEntity>()
            json.optJSONArray("events")?.let { ev ->
                for (i in 0 until ev.length()) {
                    val pair = ev.getJSONArray(i)
                    val id = ids.getOrNull(pair.getInt(0)) ?: continue
                    val at = pair.getLong(1)
                    if ((id to at) !in have) add += PlayEventEntity(songId = id, playedAt = at, listenedMs = pair.optLong(2, 0L))
                }
            }
            if (add.isNotEmpty()) add.chunked(500).forEach { dao.insertEvents(it) }
        }

        json.optJSONArray("edits")?.forEachObj { o ->
            val id = resolve(o.optJSONObject("s")) ?: return@forEachObj
            val coverPath = o.optString("cover").takeIf { it.isNotBlank() && it != "null" }?.let { name ->
                files[name]?.let { bytes -> File(coversDir, "${id}_${System.currentTimeMillis()}.jpg").apply { writeBytes(bytes) }.absolutePath }
            }
            fun str(k: String) = o.optString(k).takeIf { it.isNotBlank() && it != "null" && !o.isNull(k) }
            fun int(k: String) = if (o.isNull(k)) null else o.optInt(k).takeIf { it > 0 }
            dao.upsertEdit(
                SongEditEntity(id, str("title"), str("artist"), str("album"), str("genre"), int("year"), int("track"),
                    coverPath ?: dao.edit(id)?.coverPath, System.currentTimeMillis())
            )
            touched += id
        }

        json.optJSONArray("lyrics")?.forEachObj { o ->
            val id = resolve(o.optJSONObject("s")) ?: return@forEachObj
            val bytes = files[o.optString("file")] ?: return@forEachObj
            lyricsDir.mkdirs()
            File(lyricsDir, "$id.lrc").writeBytes(bytes)
            touched += id
        }

        json.optJSONArray("lyricsOffsets")?.let { arr ->
            val e = offsets.edit()
            arr.forEachObj { o -> resolve(o.optJSONObject("s"))?.let { e.putLong(it.toString(), o.optLong("ms")) } }
            e.apply()
        }

        json.optJSONArray("artists")?.forEachObj { o ->
            val bytes = files[o.optString("file")] ?: return@forEachObj
            artistImages.setFromBytes(o.optString("name"), bytes, minPx = 1)
        }

        Summary(plCount, favCount, touched.size)
    }

    private inline fun JSONArray.forEachObj(block: (JSONObject) -> Unit) {
        for (i in 0 until length()) optJSONObject(i)?.let(block)
    }
}
