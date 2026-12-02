package com.satish.musicplayer.data.repository

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import com.satish.musicplayer.data.db.SongDao
import com.satish.musicplayer.data.db.SongEntity
import com.satish.musicplayer.data.db.SortOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class LibrarySyncState(
    val isSyncing: Boolean = false,
    val scannedCount: Int = 0,
    val lastError: String? = null,
)

class MediaStoreRepository(
    private val context: Context,
    private val songDao: SongDao,
) {
    private val syncMutex = Mutex()

    private val _syncState = MutableStateFlow(LibrarySyncState())
    val syncState: StateFlow<LibrarySyncState> = _syncState.asStateFlow()

    fun observeTotalCount(): Flow<Int> = songDao.observeTotalCount()

    fun observeSongs(query: String, sortOption: SortOption): Flow<List<SongEntity>> {
        val trimmed = query.trim()
        val hasQuery = if (trimmed.isEmpty()) 0 else 1
        val pattern = if (trimmed.isEmpty()) "" else buildLikePattern(trimmed)
        return when (sortOption) {
            SortOption.TITLE_ASC -> songDao.observeTitleAsc(hasQuery, pattern)
            SortOption.TITLE_DESC -> songDao.observeTitleDesc(hasQuery, pattern)
            SortOption.ARTIST_ASC -> songDao.observeArtistAsc(hasQuery, pattern)
            SortOption.ALBUM_ASC -> songDao.observeAlbumAsc(hasQuery, pattern)
            SortOption.YEAR_DESC -> songDao.observeYearDesc(hasQuery, pattern)
            SortOption.YEAR_ASC -> songDao.observeYearAsc(hasQuery, pattern)
        }
    }

    /**
     * Queries MediaStore on [Dispatchers.IO] and syncs additions, updates, and deletions into
     * Room using 500-row chunked batches so 7,000+ track libraries remain responsive.
     */
    suspend fun syncLibrary(): Result<Int> = withContext(Dispatchers.IO) {
        if (syncMutex.isLocked) {
            return@withContext Result.success(_syncState.value.scannedCount)
        }
        syncMutex.withLock {
            _syncState.value = LibrarySyncState(isSyncing = true, scannedCount = 0, lastError = null)
            try {
                val scannedIds = HashSet<Long>(8192)
                val batch = ArrayList<SongEntity>(BATCH_SIZE)
                var totalScanned = 0

                val projection = arrayOf(
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.YEAR,
                    MediaStore.Audio.Media.DURATION,
                    MediaStore.Audio.Media.ALBUM_ID,
                    MediaStore.Audio.Media.DATE_MODIFIED,
                )

                val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 0"
                val sortOrder = "${MediaStore.Audio.Media._ID} ASC"

                context.contentResolver.query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    null,
                    sortOrder,
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                    val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                    val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                    val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                    val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                    val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                    val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                    val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val contentUri = ContentUris.withAppendedId(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                            id,
                        ).toString()

                        val rawTitle = cursor.getString(titleCol)?.trim().orEmpty()
                        val rawArtist = cursor.getString(artistCol)?.trim().orEmpty()
                        val rawAlbum = cursor.getString(albumCol)?.trim().orEmpty()

                        val entity = SongEntity(
                            id = id,
                            contentUri = contentUri,
                            title = rawTitle.ifEmpty { "Unknown Track" },
                            artist = if (rawArtist.isEmpty() || rawArtist == "<unknown>") "Unknown Artist" else rawArtist,
                            album = if (rawAlbum.isEmpty() || rawAlbum == "<unknown>") "Unknown Album" else rawAlbum,
                            year = cursor.getInt(yearCol).coerceAtLeast(0),
                            durationMs = cursor.getLong(durationCol).coerceAtLeast(0L),
                            albumId = cursor.getLong(albumIdCol),
                            dateModified = cursor.getLong(modifiedCol),
                        )

                        scannedIds.add(id)
                        batch.add(entity)
                        totalScanned++

                        if (batch.size >= BATCH_SIZE) {
                            songDao.upsertBatch(batch.toList())
                            batch.clear()
                            _syncState.value = LibrarySyncState(
                                isSyncing = true,
                                scannedCount = totalScanned,
                                lastError = null,
                            )
                        }
                    }

                    if (batch.isNotEmpty()) {
                        songDao.upsertBatch(batch.toList())
                        batch.clear()
                    }
                }

                // Remove songs deleted from the device since last scan (chunked for SQLite parameter limit)
                val existingIds = songDao.getAllIds()
                val removedIds = existingIds.filter { it !in scannedIds }
                if (removedIds.isNotEmpty()) {
                    removedIds.chunked(BATCH_SIZE).forEach { chunk ->
                        songDao.deleteByIds(chunk)
                    }
                }

                _syncState.value = LibrarySyncState(
                    isSyncing = false,
                    scannedCount = totalScanned,
                    lastError = null,
                )
                Result.success(totalScanned)
            } catch (t: Throwable) {
                _syncState.value = LibrarySyncState(
                    isSyncing = false,
                    scannedCount = _syncState.value.scannedCount,
                    lastError = t.message ?: "Failed to scan audio library",
                )
                Result.failure(t)
            }
        }
    }

    private fun buildLikePattern(query: String): String {
        val escaped = query
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        return "%$escaped%"
    }

    companion object {
        const val BATCH_SIZE = 500
    }
}
