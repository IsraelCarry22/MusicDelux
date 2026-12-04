package com.musicdelux.player.data

import com.musicdelux.player.data.db.PlayStatEntity
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.util.Calendar
import kotlin.random.Random

/** Campo que se puede usar en una regla. */
enum class RuleField(val key: String, val label: String, val kind: Kind) {
    TITLE("title", "Título", Kind.TEXT),
    ARTIST("artist", "Artista", Kind.TEXT),
    ALBUM("album", "Álbum", Kind.TEXT),
    GENRE("genre", "Género", Kind.TEXT),
    FOLDER("folder", "Carpeta", Kind.TEXT),
    FORMAT("format", "Formato (mp3, flac…)", Kind.TEXT),
    YEAR("year", "Año", Kind.NUMBER),
    DURATION("duration", "Duración (minutos)", Kind.NUMBER),
    PLAYS("plays", "Reproducciones", Kind.NUMBER),
    LAST_PLAYED("last_played", "Última vez escuchada", Kind.DAYS),
    ADDED("added", "Fecha en que se agregó", Kind.DAYS),
    FAVORITE("favorite", "Favorita", Kind.BOOL);

    enum class Kind { TEXT, NUMBER, DAYS, BOOL }

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: TITLE
    }
}

enum class RuleOp(val key: String, val label: String) {
    CONTAINS("contains", "contiene"),
    NOT_CONTAINS("not_contains", "no contiene"),
    IS("is", "es"),
    IS_NOT("is_not", "no es"),
    STARTS("starts", "empieza con"),
    GT("gt", "mayor que"),
    LT("lt", "menor que"),
    EQ("eq", "igual a"),
    WITHIN("within", "en los últimos (días)"),
    BEFORE("before", "hace más de (días)"),
    NEVER("never", "nunca"),
    YES("yes", "sí"),
    NO("no", "no");

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: CONTAINS
        fun forKind(kind: RuleField.Kind): List<RuleOp> = when (kind) {
            RuleField.Kind.TEXT -> listOf(CONTAINS, NOT_CONTAINS, IS, IS_NOT, STARTS)
            RuleField.Kind.NUMBER -> listOf(GT, LT, EQ)
            RuleField.Kind.DAYS -> listOf(WITHIN, BEFORE, NEVER)
            RuleField.Kind.BOOL -> listOf(YES, NO)
        }
    }
}

data class Rule(val field: RuleField, val op: RuleOp, val value: String = "") {
    val needsValue: Boolean get() = op !in setOf(RuleOp.NEVER, RuleOp.YES, RuleOp.NO)
}

enum class RuleSort(val key: String, val label: String) {
    TITLE("title", "Título"),
    ARTIST("artist", "Artista"),
    MOST_PLAYED("most_played", "Más escuchadas"),
    LEAST_PLAYED("least_played", "Menos escuchadas"),
    RECENTLY_PLAYED("recently_played", "Escuchadas recientemente"),
    RECENTLY_ADDED("recently_added", "Agregadas recientemente"),
    YEAR("year", "Año"),
    RANDOM("random", "Aleatorio (cambia cada día)");

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: TITLE
    }
}

/** Lista inteligente ya evaluada. */
data class RulePlaylist(
    val id: Long,
    val name: String,
    val rules: List<Rule>,
    val matchAll: Boolean,
    val sort: RuleSort,
    val limit: Int,
    val songs: List<Song>,
)

object RuleCodec {
    fun encode(rules: List<Rule>): String = JSONArray().apply {
        rules.forEach { put(JSONObject().put("f", it.field.key).put("o", it.op.key).put("v", it.value)) }
    }.toString()

    fun decode(json: String): List<Rule> = runCatching {
        val a = JSONArray(json)
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Rule(RuleField.of(o.optString("f")), RuleOp.of(o.optString("o")), o.optString("v"))
        }
    }.getOrDefault(emptyList())
}

object RuleEngine {
    private val marks = "\\p{Mn}+".toRegex()
    private fun norm(s: String?) = marks.replace(Normalizer.normalize((s ?: "").lowercase(), Normalizer.Form.NFD), "").trim()

    fun evaluate(
        songs: List<Song>, rules: List<Rule>, matchAll: Boolean, sort: RuleSort, limit: Int,
        stats: Map<Long, PlayStatEntity>, favorites: Set<Long>,
    ): List<Song> {
        val now = System.currentTimeMillis()
        val day = 24L * 3600 * 1000
        fun matches(s: Song, r: Rule): Boolean {
            val st = stats[s.id]
            return when (r.field.kind) {
                RuleField.Kind.TEXT -> {
                    val v = norm(
                        when (r.field) {
                            RuleField.TITLE -> s.title
                            RuleField.ARTIST -> s.displayArtist
                            RuleField.ALBUM -> s.displayAlbum
                            RuleField.GENRE -> s.genre
                            RuleField.FOLDER -> s.folderName + " " + s.folderPath
                            else -> s.path.substringAfterLast('.', "")
                        }
                    )
                    val q = norm(r.value)
                    when (r.op) {
                        RuleOp.CONTAINS -> v.contains(q)
                        RuleOp.NOT_CONTAINS -> !v.contains(q)
                        RuleOp.IS -> v == q
                        RuleOp.IS_NOT -> v != q
                        RuleOp.STARTS -> v.startsWith(q)
                        else -> true
                    }
                }
                RuleField.Kind.NUMBER -> {
                    val v = when (r.field) {
                        RuleField.YEAR -> s.year.toDouble()
                        RuleField.DURATION -> s.duration / 60_000.0
                        else -> (st?.playCount ?: 0).toDouble()
                    }
                    val q = r.value.replace(',', '.').toDoubleOrNull() ?: return false
                    when (r.op) {
                        RuleOp.GT -> v > q
                        RuleOp.LT -> v < q
                        else -> if (r.field == RuleField.DURATION) kotlin.math.abs(v - q) < 0.5 else v == q
                    }
                }
                RuleField.Kind.DAYS -> {
                    val t = if (r.field == RuleField.ADDED) s.dateAdded * 1000 else (st?.lastPlayed ?: 0L)
                    val days = r.value.toLongOrNull() ?: 0
                    when (r.op) {
                        RuleOp.NEVER -> t == 0L
                        RuleOp.WITHIN -> t > 0 && now - t <= days * day
                        else -> t > 0 && now - t > days * day
                    }
                }
                RuleField.Kind.BOOL -> (s.id in favorites) == (r.op == RuleOp.YES)
            }
        }

        val filtered = if (rules.isEmpty()) songs else songs.filter { s ->
            if (matchAll) rules.all { matches(s, it) } else rules.any { matches(s, it) }
        }
        val cal = Calendar.getInstance()
        val sorted = when (sort) {
            RuleSort.TITLE -> filtered.sortedBy { norm(it.title) }
            RuleSort.ARTIST -> filtered.sortedWith(compareBy<Song> { norm(it.displayArtist) }.thenBy { it.albumId }.thenBy { it.track })
            RuleSort.MOST_PLAYED -> filtered.sortedByDescending { stats[it.id]?.playCount ?: 0 }
            RuleSort.LEAST_PLAYED -> filtered.sortedBy { stats[it.id]?.playCount ?: 0 }
            RuleSort.RECENTLY_PLAYED -> filtered.sortedByDescending { stats[it.id]?.lastPlayed ?: 0 }
            RuleSort.RECENTLY_ADDED -> filtered.sortedByDescending { it.dateAdded }
            RuleSort.YEAR -> filtered.sortedByDescending { it.year }
            RuleSort.RANDOM -> filtered.shuffled(Random(cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)))
        }
        return if (limit > 0) sorted.take(limit) else sorted
    }
}
