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
    fun `7500 track bulk upsert plus 550 additions and 100 deletions with indexed sort and search`() = runBlocking {
        // 1. Insert 7,500 synthetic audio tracks in 500-row batches
        val initialTracks = (1L..7500L).map { id ->
            syntheticSong(
                id = id,
                title = "Track ${id.toString().padStart(4, '0')} - Raga ${('A' + (id % 26).toInt())}",
                artist = "Artist ${(id % 120).toString().padStart(3, '0')}",
                album = "Album ${(id % 80).toString().padStart(2, '0')}",
                year = 1980 + (id % 46).toInt(),
            )
        }

        initialTracks.chunked(MediaStoreRepository.BATCH_SIZE).forEach { batch ->
            songDao.upsertBatch(batch)
        }

        assertEquals(7500, songDao.observeTotalCount().first())

        // 2. Incremental rescan: add 550 new tracks ("plus files"), update 50 existing, delete 100
        val newTracks = (7501L..8050L).map { id ->
            syntheticSong(
                id = id,
                title = "Midnight Espresso ${id}",
                artist = "Late Night Trio",
                album = "Coffee Sessions",
                year = 2025,
            )
        }
        val updatedTracks = (1L..50L).map { id ->
            syntheticSong(
                id = id,
                title = "Updated Track $id",
                artist = "Artist Updated",
                album = "Remastered Album",
                year = 2026,
            )
        }

        (newTracks + updatedTracks).chunked(MediaStoreRepository.BATCH_SIZE).forEach { batch ->
            songDao.upsertBatch(batch)
        }

        val deletedIds = (101L..200L).toList()
        deletedIds.chunked(MediaStoreRepository.BATCH_SIZE).forEach { chunk ->
            songDao.deleteByIds(chunk)
        }

        val allIds = songDao.getAllIds()
        assertEquals(7950, allIds.size)
        assertEquals(allIds.size, allIds.toSet().size) // Zero duplicate primary keys
        assertTrue(deletedIds.none { it in allIds })

        // 3. Verify all 4 sort modes + ascending/descending variants execute cleanly on 7,950 rows
        val titleAsc = songDao.observeTitleAsc(0, "").first()
        val titleDesc = songDao.observeTitleDesc(0, "").first()
        val artistAsc = songDao.observeArtistAsc(0, "").first()
        val albumAsc = songDao.observeAlbumAsc(0, "").first()
        val yearDesc = songDao.observeYearDesc(0, "").first()
        val yearAsc = songDao.observeYearAsc(0, "").first()

        assertEquals(7950, titleAsc.size)
        assertEquals(7950, titleDesc.size)
        assertEquals(7950, artistAsc.size)
        assertEquals(7950, albumAsc.size)
        assertEquals(7950, yearDesc.size)
        assertEquals(7950, yearAsc.size)

        assertTrue(titleAsc.first().title.compareTo(titleAsc.last().title, ignoreCase = true) <= 0)
        assertTrue(titleDesc.first().title.compareTo(titleDesc.last().title, ignoreCase = true) >= 0)
        assertTrue(artistAsc.first().artist.compareTo(artistAsc.last().artist, ignoreCase = true) <= 0)
        assertTrue(albumAsc.first().album.compareTo(albumAsc.last().album, ignoreCase = true) <= 0)
        assertTrue(yearDesc.first().year >= yearDesc.last().year)

        // 4. Verify partial-string search filtering across title, artist, and album
        val espressoMatches = songDao.observeTitleAsc(1, "%Espresso%").first()
        assertEquals(550, espressoMatches.size)

        val artistMatches = songDao.observeArtistAsc(1, "%Late Night%").first()
        assertEquals(550, artistMatches.size)

        val albumMatches = songDao.observeAlbumAsc(1, "%Remastered%").first()
        assertEquals(50, albumMatches.size)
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
