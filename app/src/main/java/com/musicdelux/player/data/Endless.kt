package com.musicdelux.player.data

import kotlin.math.ln
import kotlin.random.Random

/** Elige qué sigue cuando se acaba la cola en "Reproducción sin fin". */
object Endless {
    /**
     * Canciones parecidas a [seed]: mismo artista, género o álbum pesan más; las que más escuchas
     * suben un poco; hay algo de azar para que no sea siempre igual. Nada de lo que ya está en la cola.
     */
    fun pick(seed: Song, library: List<Song>, plays: Map<Long, Int>, exclude: Set<Long>, count: Int = 10): List<Song> {
        val candidates = library.filter { it.id !in exclude && it.id != seed.id }
        if (candidates.isEmpty()) return emptyList()
        val artist = seed.artist.lowercase()
        val genre = seed.genre?.lowercase()
        val scored = candidates.map { s ->
            var score = Random.nextFloat() * 1.5f
            if (s.artist.lowercase() == artist && artist.isNotBlank() && artist != "<unknown>") score += 3f
            if (genre != null && genre.isNotBlank() && s.genre?.lowercase() == genre) score += 2f
            if (s.albumId == seed.albumId) score += 0.5f
            score += ln((plays[s.id] ?: 0) + 1f) * 0.5f
            s to score
        }
        // No todo del mismo artista seguido: máximo 3 por artista.
        val perArtist = HashMap<String, Int>()
        return scored.sortedByDescending { it.second }.map { it.first }.filter { s ->
            val n = perArtist.getOrDefault(s.artist.lowercase(), 0)
            if (n >= 3) false else { perArtist[s.artist.lowercase()] = n + 1; true }
        }.take(count)
    }
}
