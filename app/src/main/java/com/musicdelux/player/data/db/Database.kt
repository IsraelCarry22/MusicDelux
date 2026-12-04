package com.musicdelux.player.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

@Entity(tableName = "playlist_songs", primaryKeys = ["playlistId", "songId"])
data class PlaylistSongEntity(
    val playlistId: Long,
    val songId: Long,
    val position: Int,
    val addedAt: Long,
)

@Entity(tableName = "favorites")
data class FavoriteEntity(@PrimaryKey val songId: Long, val addedAt: Long)

@Entity(tableName = "play_stats")
data class PlayStatEntity(@PrimaryKey val songId: Long, val playCount: Int, val lastPlayed: Long)

/** Cada reproducción con su fecha (para "lo más escuchado este mes"). */
@Entity(tableName = "play_events", indices = [Index("playedAt")])
data class PlayEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val songId: Long,
    val playedAt: Long,
    /** Tiempo que de verdad sonó (sin pausas ni saltos). 0 en el historial anterior a v0.9.0. */
    @androidx.room.ColumnInfo(defaultValue = "0") val listenedMs: Long = 0,
)

data class SongPlays(val songId: Long, val plays: Int)

/** Etiquetas editadas por el usuario (null = usar el valor original del archivo). */
@Entity(tableName = "song_edits")
data class SongEditEntity(
    @PrimaryKey val songId: Long,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val track: Int? = null,
    val coverPath: String? = null,
    val updatedAt: Long,
)

/** Lista inteligente: se llena sola según reglas (JSON). */
@Entity(tableName = "smart_playlists")
data class SmartPlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val rules: String,
    val matchAll: Boolean = true,
    val sortBy: String = "title",
    val maxSongs: Int = 0,
    val createdAt: Long,
)

/** Volumen medido de cada canción (LUFS aproximados) para normalizar. */
@Entity(tableName = "loudness")
data class LoudnessEntity(@PrimaryKey val songId: Long, val lufs: Float, val analyzedAt: Long)

@Dao
interface MusicDao {
    // ---- Listas inteligentes ----
    @Query("SELECT * FROM smart_playlists ORDER BY createdAt")
    fun smartPlaylists(): Flow<List<SmartPlaylistEntity>>

    @Query("SELECT * FROM smart_playlists")
    suspend fun allSmartPlaylists(): List<SmartPlaylistEntity>

    @Upsert
    suspend fun upsertSmartPlaylist(p: SmartPlaylistEntity): Long

    @Query("DELETE FROM smart_playlists WHERE id = :id")
    suspend fun deleteSmartPlaylist(id: Long)

    // ---- Volumen ----
    @Query("SELECT * FROM loudness")
    fun loudness(): Flow<List<LoudnessEntity>>

    @Upsert
    suspend fun upsertLoudness(l: LoudnessEntity)

    // ---- Estadísticas / respaldo ----
    @Query("SELECT * FROM play_events WHERE playedAt >= :from AND playedAt < :to ORDER BY playedAt")
    suspend fun eventsBetween(from: Long, to: Long): List<PlayEventEntity>

    /** Se actualiza sola cada vez que se registra una reproducción (estadísticas en vivo). */
    @Query("SELECT * FROM play_events WHERE playedAt >= :from ORDER BY playedAt")
    fun eventsSinceFlow(from: Long): Flow<List<PlayEventEntity>>

    @Query("SELECT MIN(playedAt) FROM play_events")
    suspend fun firstEventTime(): Long?

    @Query("SELECT * FROM play_events")
    suspend fun allEvents(): List<PlayEventEntity>

    @Insert
    suspend fun insertEvents(e: List<PlayEventEntity>)

    @Query("SELECT * FROM favorites")
    suspend fun allFavorites(): List<FavoriteEntity>

    @Query("SELECT * FROM playlists")
    suspend fun allPlaylists(): List<PlaylistEntity>

    @Query("SELECT * FROM playlist_songs ORDER BY position")
    suspend fun allPlaylistSongs(): List<PlaylistSongEntity>

    @Query("SELECT * FROM play_stats")
    suspend fun allStats(): List<PlayStatEntity>

    @Query("SELECT * FROM song_edits")
    suspend fun allEdits(): List<SongEditEntity>

    @Insert
    suspend fun insertEvent(e: PlayEventEntity)

    /** Suma tiempo escuchado a la última reproducción registrada de la canción. */
    @Query("UPDATE play_events SET listenedMs = listenedMs + :ms WHERE id = (SELECT MAX(id) FROM play_events WHERE songId = :songId)")
    suspend fun addListened(songId: Long, ms: Long)

    @Query("SELECT * FROM song_edits")
    fun edits(): Flow<List<SongEditEntity>>

    @Query("SELECT COUNT(*) FROM song_edits WHERE coverPath = :path")
    suspend fun coverRefs(path: String): Int

    @Query("SELECT * FROM song_edits WHERE songId = :id")
    suspend fun edit(id: Long): SongEditEntity?

    @Upsert
    suspend fun upsertEdit(e: SongEditEntity)

    @Query("DELETE FROM song_edits WHERE songId = :id")
    suspend fun deleteEdit(id: Long)

    @Query("SELECT songId, COUNT(*) AS plays FROM play_events WHERE playedAt >= :since GROUP BY songId ORDER BY plays DESC")
    fun playsSince(since: Long): Flow<List<SongPlays>>

    @Query("DELETE FROM play_events")
    suspend fun clearEvents()

    @Query("SELECT * FROM playlists ORDER BY createdAt")
    fun playlists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlist_songs ORDER BY position")
    fun playlistSongs(): Flow<List<PlaylistSongEntity>>

    @Insert
    suspend fun insertPlaylist(p: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :id")
    suspend fun renamePlaylist(id: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :id")
    suspend fun clearPlaylist(id: Long)

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_songs WHERE playlistId = :id")
    suspend fun maxPosition(id: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addToPlaylist(items: List<PlaylistSongEntity>)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun removeFromPlaylist(playlistId: Long, songId: Long)

    @Query("SELECT * FROM playlist_songs WHERE playlistId = :id ORDER BY position")
    suspend fun playlistItems(id: Long): List<PlaylistSongEntity>

    @Upsert
    suspend fun upsertPlaylistItems(items: List<PlaylistSongEntity>)

    @Query("SELECT songId FROM favorites ORDER BY addedAt DESC")
    fun favorites(): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(f: FavoriteEntity)

    @Query("SELECT COUNT(*) FROM favorites WHERE songId = :id")
    suspend fun isFavorite(id: Long): Int

    @Query("DELETE FROM favorites WHERE songId = :id")
    suspend fun removeFavorite(id: Long)

    @Query("SELECT * FROM play_stats")
    fun stats(): Flow<List<PlayStatEntity>>

    @Query("SELECT * FROM play_stats WHERE songId = :id")
    suspend fun stat(id: Long): PlayStatEntity?

    @Upsert
    suspend fun upsertStat(s: PlayStatEntity)

    @Query("DELETE FROM play_stats")
    suspend fun clearStats()
}

@Database(
    entities = [PlaylistEntity::class, PlaylistSongEntity::class, FavoriteEntity::class, PlayStatEntity::class, PlayEventEntity::class, SongEditEntity::class,
        SmartPlaylistEntity::class, LoudnessEntity::class],
    version = 5,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): MusicDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `play_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `songId` INTEGER NOT NULL, `playedAt` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_play_events_playedAt` ON `play_events` (`playedAt`)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `song_edits` (`songId` INTEGER NOT NULL, `title` TEXT, `artist` TEXT, `album` TEXT, `genre` TEXT, `year` INTEGER, `track` INTEGER, `coverPath` TEXT, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`songId`))")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `smart_playlists` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `rules` TEXT NOT NULL, `matchAll` INTEGER NOT NULL, `sortBy` TEXT NOT NULL, `maxSongs` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `loudness` (`songId` INTEGER NOT NULL, `lufs` REAL NOT NULL, `analyzedAt` INTEGER NOT NULL, PRIMARY KEY(`songId`))")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `play_events` ADD COLUMN `listenedMs` INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun build(context: Context) =
            Room.databaseBuilder(context, AppDatabase::class.java, "music_delux.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .build()
    }
}
