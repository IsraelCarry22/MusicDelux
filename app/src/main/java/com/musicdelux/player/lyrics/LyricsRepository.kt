package com.musicdelux.player.lyrics

import android.content.Context
import android.net.Uri
import com.musicdelux.player.data.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Palabra con su tiempo (LRC mejorado: `<00:12.34>palabra`). */
data class LyricWord(val timeMs: Long, val text: String)

data class LyricLine(val timeMs: Long, val text: String, val words: List<LyricWord>? = null)

data class Lyrics(val lines: List<LyricLine>, val synced: Boolean, val source: String)

/**
 * Busca letras sin conexión, en este orden:
 *  1. Letra guardada/importada en la app.
 *  2. Archivo .lrc junto a la canción (mismo nombre).
 *  3. Letra incrustada en el archivo (ID3 USLT en MP3, LYRICS en FLAC).
 */
class LyricsRepository(
    private val context: Context,
    private val prefs: com.musicdelux.player.data.Prefs,
    private val net: com.musicdelux.player.data.NetworkMonitor,
) {

    private val dir = File(context.filesDir, "lyrics").apply { mkdirs() }
    /** Cambia cada vez que se guarda o borra una letra (la UI la vuelve a cargar). */
    val version = kotlinx.coroutines.flow.MutableStateFlow(0L)
    private fun stored(song: Song) = File(dir, "${song.id}.lrc")

    suspend fun load(song: Song): Lyrics? = withContext(Dispatchers.IO) {
        runCatching {
            stored(song).takeIf { it.exists() }?.readText()?.let {
                return@withContext parse(it, if (it.startsWith(LRCLIB_MARK)) "LRCLIB (guardada en la app)" else "Guardada en la app")
            }
        }
        runCatching {
            val base = song.path.substringBeforeLast('.')
            listOf("$base.lrc", "$base.LRC", "$base.txt").map(::File).firstOrNull { it.canRead() }
                ?.readText()?.let { return@withContext parse(it, "Archivo .lrc") }
        }
        runCatching {
            TagLyricsReader.read(context, song.uri)?.let { return@withContext parse(it, "Incrustada en el archivo") }
        }
        null
    }

    suspend fun importFrom(song: Song, uri: Uri): Lyrics? = withContext(Dispatchers.IO) {
        val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: return@withContext null
        stored(song).writeText(text)
        version.value++
        parse(text, "Guardada en la app")
    }

    suspend fun save(song: Song, text: String): Lyrics? = withContext(Dispatchers.IO) {
        stored(song).writeText(text)
        version.value++
        parse(text, "Guardada en la app")
    }

    suspend fun delete(song: Song) = withContext(Dispatchers.IO) {
        stored(song).delete().also { translationFile(song).delete(); version.value++ }
    }

    // ---------- En línea: LRCLIB ----------

    private val misses = context.getSharedPreferences("lyrics_missing", Context.MODE_PRIVATE)

    /** ¿Vale la pena buscarla en línea? (opción activa, hay red y no se buscó sin éxito hace poco). */
    fun canFetch(song: Song): Boolean {
        if (!prefs.onlineLyrics.value || !net.online.value) return false
        val last = misses.getLong(song.id.toString(), 0)
        return System.currentTimeMillis() - last > 3 * 86_400_000L
    }

    /** Busca la letra en LRCLIB (sincronizada si existe) y la guarda en el teléfono. */
    suspend fun fetchOnline(song: Song): Lyrics? {
        if (!canFetch(song)) return null
        val text = OnlineLyrics.find(song)
        if (text == null) {
            misses.edit().putLong(song.id.toString(), System.currentTimeMillis()).apply()
            return null
        }
        return withContext(Dispatchers.IO) {
            if (stored(song).exists()) return@withContext load(song) // el usuario puso una mientras tanto
            stored(song).writeText("$LRCLIB_MARK\n$text")
            version.value++
            parse(text, "LRCLIB (guardada en la app)")
        }
    }

    /** Descarga en segundo plano la letra de la canción que empieza a sonar, si no tiene. */
    suspend fun prefetch(song: Song) {
        if (!canFetch(song)) return
        if (load(song) == null) fetchOnline(song)
    }

    // ---------- Ajuste de sincronía (por canción) ----------

    private val offsets = context.getSharedPreferences("lyrics_offset", Context.MODE_PRIVATE)
    /** Cambia cuando se ajusta el desfase de alguna canción. */
    val offsetVersion = kotlinx.coroutines.flow.MutableStateFlow(0)

    /** Milisegundos a adelantar la letra (positivo = la letra sale antes). */
    fun offset(songId: Long): Long = offsets.getLong(songId.toString(), 0)

    fun setOffset(songId: Long, ms: Long) {
        offsets.edit().apply { if (ms == 0L) remove(songId.toString()) else putLong(songId.toString(), ms) }.apply()
        offsetVersion.value++
    }

    // ---------- Traducción ----------

    private fun translationFile(song: Song) = File(dir, "${song.id}.tr.txt")

    /** Traducción guardada (una línea por línea de la letra) o null. */
    suspend fun savedTranslation(song: Song): List<String>? = withContext(Dispatchers.IO) {
        translationFile(song).takeIf { it.exists() }?.readLines()
    }

    /** Traduce las líneas al idioma del teléfono y guarda el resultado. */
    suspend fun translate(song: Song, lines: List<String>): List<String>? {
        if (!net.online.value) return null
        val target = java.util.Locale.getDefault().language.ifBlank { "es" }
        val out = OnlineLyrics.translate(lines, target) ?: return null
        withContext(Dispatchers.IO) { translationFile(song).writeText(out.joinToString("\n")) }
        return out
    }

    companion object {
        private const val LRCLIB_MARK = "[re:LRCLIB]"
        private val TIME = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
        private val WORD = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")
        private val TAG = Regex("""^\[(ar|ti|al|by|offset|length|re|ve|au):.*]$""", RegexOption.IGNORE_CASE)

        private fun toMs(m: MatchResult): Long {
            val frac = m.groupValues[3]
            val ms = when (frac.length) { 0 -> 0L; 1 -> frac.toLong() * 100; 2 -> frac.toLong() * 10; else -> frac.take(3).toLong() }
            return m.groupValues[1].toLong() * 60_000 + m.groupValues[2].toLong() * 1000 + ms
        }

        /** Palabras con tiempo dentro de una línea; null si la línea no las trae. */
        private fun parseWords(content: String): List<LyricWord>? {
            val tags = WORD.findAll(content).toList()
            if (tags.isEmpty()) return null
            return tags.mapIndexedNotNull { i, m ->
                val end = if (i + 1 < tags.size) tags[i + 1].range.first else content.length
                val word = content.substring(m.range.last + 1, end)
                if (word.isBlank()) null else LyricWord(toMs(m), word)
            }.takeIf { it.isNotEmpty() }
        }

        fun parse(raw: String, source: String): Lyrics? {
            val text = raw.removePrefix("﻿").replace("\r\n", "\n").replace('\r', '\n')
            val synced = ArrayList<LyricLine>()
            val plain = ArrayList<String>()
            for (line in text.lines()) {
                val t = line.trim()
                if (TAG.matches(t)) continue
                val matches = TIME.findAll(t).toList()
                if (matches.isNotEmpty()) {
                    val rawContent = t.substring(matches.last().range.last + 1).trim()
                    val words = parseWords(rawContent)
                    val content = WORD.replace(rawContent, "").replace(Regex("""\s+"""), " ").trim()
                    for (m in matches) {
                        val min = m.groupValues[1].toLong()
                        val sec = m.groupValues[2].toLong()
                        val frac = m.groupValues[3]
                        val ms = when (frac.length) {
                            0 -> 0L; 1 -> frac.toLong() * 100; 2 -> frac.toLong() * 10; else -> frac.take(3).toLong()
                        }
                        synced += LyricLine(min * 60_000 + sec * 1000 + ms, content, words)
                    }
                } else plain += line.trimEnd()
            }
            return when {
                synced.isNotEmpty() -> Lyrics(synced.sortedBy { it.timeMs }, true, source)
                plain.any { it.isNotBlank() } -> Lyrics(
                    plain.dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }.map { LyricLine(-1, it) },
                    false, source
                )
                else -> null
            }
        }
    }
}
