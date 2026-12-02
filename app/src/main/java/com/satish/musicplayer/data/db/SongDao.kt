package com.satish.musicplayer.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface SongDao {

    @Upsert
    suspend fun upsertBatch(songs: List<SongEntity>)

    @Query("SELECT id FROM songs")
    suspend fun getAllIds(): List<Long>

    @Query("SELECT id FROM songs WHERE isFavorite = 1")
    suspend fun getFavoriteIds(): List<Long>

    @Query("UPDATE songs SET isFavorite = :isFavorite WHERE id = :songId")
    suspend fun setFavorite(songId: Long, isFavorite: Boolean)

    @Query("SELECT isFavorite FROM songs WHERE id = :songId")
    fun observeIsFavorite(songId: Long): Flow<Boolean?>

    @Query("DELETE FROM songs WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("SELECT COUNT(*) FROM songs")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM songs WHERE isFavorite = 1")
    fun observeFavoriteCount(): Flow<Int>

    @Query(
        """
        SELECT * FROM songs
        WHERE (:favoritesOnly = 0 OR isFavorite = 1)
          AND (:hasQuery = 0 OR title LIKE :pattern ESCAPE '\' OR artist LIKE :pattern ESCAPE '\' OR album LIKE :pattern ESCAPE '\')
        ORDER BY title COLLATE NOCASE ASC
        """
    )
    fun observeTitleAsc(hasQuery: Int, pattern: String, favoritesOnly: Int = 0): Flow<List<SongEntity>>

    @Query(
        """
        SELECT * FROM songs
        WHERE (:favoritesOnly = 0 OR isFavorite = 1)
          AND (:hasQuery = 0 OR title LIKE :pattern ESCAPE '\' OR artist LIKE :pattern ESCAPE '\' OR album LIKE :pattern ESCAPE '\')
        ORDER BY title COLLATE NOCASE DESC
        """
    )
    fun observeTitleDesc(hasQuery: Int, pattern: String, favoritesOnly: Int = 0): Flow<List<SongEntity>>

    @Query(
        """
        SELECT * FROM songs
        WHERE (:favoritesOnly = 0 OR isFavorite = 1)
          AND (:hasQuery = 0 OR title LIKE :pattern ESCAPE '\' OR artist LIKE :pattern ESCAPE '\' OR album LIKE :pattern ESCAPE '\')
        ORDER BY artist COLLATE NOCASE ASC, album COLLATE NOCASE ASC, title COLLATE NOCASE ASC
        """
    )
    fun observeArtistAsc(hasQuery: Int, pattern: String, favoritesOnly: Int = 0): Flow<List<SongEntity>>

    @Query(
        """
        SELECT * FROM songs
        WHERE (:favoritesOnly = 0 OR isFavorite = 1)
          AND (:hasQuery = 0 OR title LIKE :pattern ESCAPE '\' OR artist LIKE :pattern ESCAPE '\' OR album LIKE :pattern ESCAPE '\')
        ORDER BY album COLLATE NOCASE ASC, title COLLATE NOCASE ASC
        """
    )
    fun observeAlbumAsc(hasQuery: Int, pattern: String, favoritesOnly: Int = 0): Flow<List<SongEntity>>

    @Query(
        """
        SELECT * FROM songs
        WHERE (:favoritesOnly = 0 OR isFavorite = 1)
          AND (:hasQuery = 0 OR title LIKE :pattern ESCAPE '\' OR artist LIKE :pattern ESCAPE '\' OR album LIKE :pattern ESCAPE '\')
        ORDER BY year DESC, title COLLATE NOCASE ASC
        """
    )
    fun observeYearDesc(hasQuery: Int, pattern: String, favoritesOnly: Int = 0): Flow<List<SongEntity>>

    @Query(
        """
        SELECT * FROM songs
        WHERE (:favoritesOnly = 0 OR isFavorite = 1)
          AND (:hasQuery = 0 OR title LIKE :pattern ESCAPE '\' OR artist LIKE :pattern ESCAPE '\' OR album LIKE :pattern ESCAPE '\')
        ORDER BY CASE WHEN year <= 0 THEN 1 ELSE 0 END ASC, year ASC, title COLLATE NOCASE ASC
        """
    )
    fun observeYearAsc(hasQuery: Int, pattern: String, favoritesOnly: Int = 0): Flow<List<SongEntity>>
}
