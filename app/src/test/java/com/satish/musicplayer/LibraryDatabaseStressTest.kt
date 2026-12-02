package com.satish.musicplayer

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.satish.musicplayer.data.db.MusicDatabase
import com.satish.musicplayer.data.db.SongDao
import com.satish.musicplayer.data.db.SongEntity
import com.satish.musicplayer.data.repository.MediaStoreRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LibraryDatabaseStressTest {

    private lateinit var database: MusicDatabase
    private lateinit var songDao: SongDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MusicDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        songDao = database.songDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `7500 track multi-format stress test with incremental add, favorites toggle, sort and search`() = runBlocking {
        val formats = listOf("mp3", "flac", "m4a", "wav", "ogg", "opus")

        // 1. Insert 7,500 multi-format tracks in 500-row batches
        val initialTracks = (1L..7500L).map { id ->
            val ext = formats[(id % formats.size).toInt()]
            syntheticSong(
                id = id,
                title = "Track ${id.toString().padStart(4, '0')}.$ext - Raga ${('A' + (id % 26).toInt())}",
                artist = "Artist ${(id % 120).toString().padStart(3, '0')}",
                album = "Album ${(id % 80).toString().padStart(2, '0')}",
                year = 1980 + (id % 46).toInt(),
            )
        }

        initialTracks.chunked(MediaStoreRepository.BATCH_SIZE).forEach { batch ->
            songDao.upsertBatch(batch)
        }
        assertEquals(7500, songDao.observeTotalCount().first())

        // 2. Incrementally add 500 more tracks
        val addedTracks = (7501L..8000L).map { id ->
            syntheticSong(
                id = id,
                title = "Espresso Session $id.flac",
                artist = "Late Night Trio",
                album = "Coffee Sessions",
                year = 2025,
            )
        }
        addedTracks.chunked(MediaStoreRepository.BATCH_SIZE).forEach { batch ->
            songDao.upsertBatch(batch)
        }
        assertEquals(8000, songDao.observeTotalCount().first())

        // 3. Toggle Favorites across 500 tracks and verify persistence + Favorites filter query
        for (id in 1L..500L) {
            songDao.setFavorite(id, true)
        }
        assertEquals(500, songDao.observeFavoriteCount().first())

        val favoriteTracks = songDao.observeTitleAsc(hasQuery = 0, pattern = "", favoritesOnly = 1).first()
        assertEquals(500, favoriteTracks.size)
        assertTrue(favoriteTracks.all { it.isFavorite })

        // Unstar one track and verify persistence
        songDao.setFavorite(42L, false)
        assertEquals(false, songDao.observeIsFavorite(42L).first())
        assertEquals(499, songDao.observeFavoriteCount().first())

        // Re-star track 42
        songDao.setFavorite(42L, true)
        assertEquals(true, songDao.observeIsFavorite(42L).first())
        assertEquals(500, songDao.observeFavoriteCount().first())

        // 4. Verify all sort queries execute cleanly across all 8,000 rows
        assertEquals(8000, songDao.observeTitleAsc(0, "", 0).first().size)
        assertEquals(8000, songDao.observeTitleDesc(0, "", 0).first().size)
        assertEquals(8000, songDao.observeArtistAsc(0, "", 0).first().size)
        assertEquals(8000, songDao.observeAlbumAsc(0, "", 0).first().size)
        assertEquals(8000, songDao.observeYearDesc(0, "", 0).first().size)
        assertEquals(8000, songDao.observeYearAsc(0, "", 0).first().size)

        // 5. Partial-string search queries in All and Favorites
        val flacMatches = songDao.observeTitleAsc(1, "%Espresso%", favoritesOnly = 0).first()
        assertEquals(500, flacMatches.size)

        val favSearchMatches = songDao.observeTitleAsc(1, "%Track 0042%", favoritesOnly = 1).first()
        assertEquals(1, favSearchMatches.size)
        assertEquals(42L, favSearchMatches.first().id)
    }

    @Test
    fun `Room SQL search handles SQL injection characters safely without crashing`() = runBlocking {
        songDao.upsertBatch(
            listOf(
                syntheticSong(1L, "100% Pure 'Coffee' & \"Jazz\"; DROP TABLE songs;--", "Artist_1", "Album", 2024),
                syntheticSong(2L, "Normal Track", "Normal Artist", "Normal Album", 2024),
            )
        )

        val payloads = listOf(
            "' OR '1'='1",
            "\"; DROP TABLE songs;--",
            "100%",
            "Artist_1",
            "'; DELETE FROM songs; --",
        )

        payloads.forEach { rawQuery ->
            val pattern = MediaStoreRepository.buildLikePattern(rawQuery)
            // Must execute cleanly via bind parameters without SQL errors or table tampering
            songDao.observeTitleAsc(hasQuery = 1, pattern = pattern, favoritesOnly = 0).first()
        }

        // Verify table intact and exact literal '%' / '_' search works
        assertEquals(2, songDao.observeTotalCount().first())
        val literalPercentMatches = songDao.observeTitleAsc(
            hasQuery = 1,
            pattern = MediaStoreRepository.buildLikePattern("100%"),
            favoritesOnly = 0,
        ).first()
        assertEquals(1, literalPercentMatches.size)
        assertFalse(literalPercentMatches.first().title == "Normal Track")
    }

    private fun syntheticSong(
        id: Long,
        title: String,
        artist: String,
        album: String,
        year: Int,
    ): SongEntity {
        return SongEntity(
            id = id,
            contentUri = "content://media/external/audio/media/$id",
            title = title,
            artist = artist,
            album = album,
            year = year,
            durationMs = 180_000L + (id % 60_000L),
            albumId = (id % 500L) + 1L,
            dateModified = 1_700_000_000L + id,
        )
    }
}
