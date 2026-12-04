package com.musicdelux.player.data

import com.musicdelux.player.data.db.PlayEventEntity
import java.util.Calendar

/** Resumen anual tipo "Wrapped", calculado sin conexión con tu historial. */
data class YearStats(
    val year: Int,
    val availableYears: List<Int>,
    val plays: Int = 0,
    val minutes: Long = 0,
    val distinctSongs: Int = 0,
    val distinctArtists: Int = 0,
    val topSongs: List<Pair<Song, Int>> = emptyList(),
    val topArtists: List<Triple<String, Int, Song>> = emptyList(),
    val topGenres: List<Pair<String, Int>> = emptyList(),
    val topAlbum: Pair<Song, Int>? = null,
    val monthMinutes: List<Long> = List(12) { 0L },
    val topHour: Int? = null,
    val topWeekday: Int? = null, // Calendar.SUNDAY..SATURDAY
    val firstSong: Song? = null,
    val longestStreak: Int = 0,
    val activeDays: Int = 0,
    /** Minutos escuchados de verdad por canción y por artista. */
    val songMinutes: Map<Long, Long> = emptyMap(),
    val artistMinutes: Map<String, Long> = emptyMap(),
    /** Parte del tiempo medida de verdad (el historial anterior a v0.9.0 se estima con la duración). */
    val realTimeShare: Float = 0f,
    /** Canciones que saltaste antes de 30 s (solo con tiempo real medido). */
    val skips: Int = 0,
    val hourCounts: List<Int> = List(24) { 0 },
    val busiestDay: Pair<Int, Long>? = null, // día del año, minutos
) {
    val isEmpty: Boolean get() = plays == 0
    val topMonth: Int? get() = monthMinutes.indices.maxByOrNull { monthMinutes[it] }?.takeIf { monthMinutes[it] > 0 }
}

fun buildYearStats(year: Int, events: List<PlayEventEntity>, songs: Map<Long, Song>, years: List<Int>): YearStats {
    val valid = events.filter { songs.containsKey(it.songId) }
    if (valid.isEmpty()) return YearStats(year, years)
    val cal = Calendar.getInstance()

    val bySong = valid.groupingBy { it.songId }.eachCount()

    val artistCounts = HashMap<String, Int>()
    val artistCover = HashMap<String, Song>()
    val genreCounts = HashMap<String, Int>()
    val albumCounts = HashMap<Long, Int>()
    val albumCover = HashMap<Long, Song>()
    var minutesMs = 0L
    val months = LongArray(12)
    val hours = IntArray(24)
    val weekdays = IntArray(8)
    val days = HashSet<Int>()
    var realMs = 0L
    var skips = 0
    val songMs = HashMap<Long, Long>()
    val artistMs = HashMap<String, Long>()
    val dayMs = HashMap<Int, Long>()

    for (e in valid) {
        val s = songs.getValue(e.songId)
        artistCounts.merge(s.displayArtist, 1, Int::plus)
        artistCover.putIfAbsent(s.displayArtist, s)
        s.genre?.takeIf { it.isNotBlank() }?.let { genreCounts.merge(it, 1, Int::plus) }
        albumCounts.merge(s.albumId, 1, Int::plus)
        albumCover.putIfAbsent(s.albumId, s)
        // Tiempo real escuchado; si no se midió (historial antiguo), se estima con la duración.
        val ms = if (e.listenedMs > 0) e.listenedMs else s.duration
        if (e.listenedMs > 0) { realMs += e.listenedMs; if (e.listenedMs < 30_000 && s.duration > 45_000) skips++ }
        minutesMs += ms
        songMs.merge(s.id, ms, Long::plus)
        artistMs.merge(s.displayArtist, ms, Long::plus)
        cal.timeInMillis = e.playedAt
        months[cal.get(Calendar.MONTH)] += ms
        dayMs.merge(cal.get(Calendar.DAY_OF_YEAR), ms, Long::plus)
        hours[cal.get(Calendar.HOUR_OF_DAY)]++
        weekdays[cal.get(Calendar.DAY_OF_WEEK)]++
        days += cal.get(Calendar.DAY_OF_YEAR)
    }

    // Racha más larga de días seguidos escuchando música.
    var best = 0; var cur = 0; var prev = -10
    for (d in days.sorted()) {
        cur = if (d == prev + 1) cur + 1 else 1
        best = maxOf(best, cur); prev = d
    }

    // El top se ordena por tiempo escuchado de verdad (a igualdad, por reproducciones).
    val topSongs = bySong.entries.sortedWith(compareByDescending<Map.Entry<Long, Int>> { songMs[it.key] ?: 0L }.thenByDescending { it.value })
        .take(10).map { songs.getValue(it.key) to it.value }
    val topAlbum = albumCounts.maxByOrNull { it.value }?.let { albumCover.getValue(it.key) to it.value }
    return YearStats(
        year = year,
        availableYears = years,
        plays = valid.size,
        minutes = minutesMs / 60_000,
        distinctSongs = bySong.size,
        distinctArtists = artistCounts.size,
        topSongs = topSongs,
        topArtists = artistCounts.entries.sortedByDescending { artistMs[it.key] ?: 0L }.take(5).map { Triple(it.key, it.value, artistCover.getValue(it.key)) },
        topGenres = genreCounts.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value },
        topAlbum = topAlbum,
        monthMinutes = months.map { it / 60_000 },
        topHour = hours.indices.maxByOrNull { hours[it] },
        topWeekday = (1..7).maxByOrNull { weekdays[it] },
        firstSong = songs[valid.minBy { it.playedAt }.songId],
        longestStreak = best,
        activeDays = days.size,
        songMinutes = songMs.mapValues { it.value / 60_000 },
        artistMinutes = artistMs.mapValues { it.value / 60_000 },
        realTimeShare = if (minutesMs > 0) realMs.toFloat() / minutesMs else 0f,
        skips = skips,
        hourCounts = hours.toList(),
        busiestDay = dayMs.maxByOrNull { it.value }?.let { it.key to it.value / 60_000 },
    )
}
