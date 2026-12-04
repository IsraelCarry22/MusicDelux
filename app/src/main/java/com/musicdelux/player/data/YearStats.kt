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
) {
    val isEmpty: Boolean get() = plays == 0
    val topMonth: Int? get() = monthMinutes.indices.maxByOrNull { monthMinutes[it] }?.takeIf { monthMinutes[it] > 0 }
}

fun buildYearStats(year: Int, events: List<PlayEventEntity>, songs: Map<Long, Song>, years: List<Int>): YearStats {
    val valid = events.filter { songs.containsKey(it.songId) }
    if (valid.isEmpty()) return YearStats(year, years)
    val cal = Calendar.getInstance()

    val bySong = valid.groupingBy { it.songId }.eachCount()
    val topSongs = bySong.entries.sortedByDescending { it.value }.take(10).map { songs.getValue(it.key) to it.value }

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

    for (e in valid) {
        val s = songs.getValue(e.songId)
        artistCounts.merge(s.displayArtist, 1, Int::plus)
        artistCover.putIfAbsent(s.displayArtist, s)
        s.genre?.takeIf { it.isNotBlank() }?.let { genreCounts.merge(it, 1, Int::plus) }
        albumCounts.merge(s.albumId, 1, Int::plus)
        albumCover.putIfAbsent(s.albumId, s)
        minutesMs += s.duration
        cal.timeInMillis = e.playedAt
        months[cal.get(Calendar.MONTH)] += s.duration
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

    val topAlbum = albumCounts.maxByOrNull { it.value }?.let { albumCover.getValue(it.key) to it.value }
    return YearStats(
        year = year,
        availableYears = years,
        plays = valid.size,
        minutes = minutesMs / 60_000,
        distinctSongs = bySong.size,
        distinctArtists = artistCounts.size,
        topSongs = topSongs,
        topArtists = artistCounts.entries.sortedByDescending { it.value }.take(5).map { Triple(it.key, it.value, artistCover.getValue(it.key)) },
        topGenres = genreCounts.entries.sortedByDescending { it.value }.take(5).map { it.key to it.value },
        topAlbum = topAlbum,
        monthMinutes = months.map { it / 60_000 },
        topHour = hours.indices.maxByOrNull { hours[it] },
        topWeekday = (1..7).maxByOrNull { weekdays[it] },
        firstSong = songs[valid.minBy { it.playedAt }.songId],
        longestStreak = best,
        activeDays = days.size,
    )
}
