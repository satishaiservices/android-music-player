package com.satish.musicplayer.data.repository

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import com.satish.musicplayer.data.db.SongDao
import com.satish.musicplayer.data.db.SongEntity
import com.satish.musicplayer.data.db.SortOption
import com.satish.musicplayer.data.security.UriSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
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

    fun observeFavoriteCount(): Flow<Int> = songDao.observeFavoriteCount()

    fun observeIsFavorite(songId: Long): Flow<Boolean?> = songDao.observeIsFavorite(songId)

    suspend fun setFavorite(songId: Long, isFavorite: Boolean) = withContext(Dispatchers.IO) {
        songDao.setFavorite(songId, isFavorite)
    }

    fun observeSongs(
        query: String,
        sortOption: SortOption,
        favoritesOnly: Boolean = false,
    ): Flow<List<SongEntity>> {
        val trimmed = query.trim()
        val hasQuery = if (trimmed.isEmpty()) 0 else 1
        val pattern = if (trimmed.isEmpty()) "" else buildLikePattern(trimmed)
        val favFlag = if (favoritesOnly) 1 else 0
        return when (sortOption) {
            SortOption.TITLE_ASC -> songDao.observeTitleAsc(hasQuery, pattern, favFlag)
            SortOption.TITLE_DESC -> songDao.observeTitleDesc(hasQuery, pattern, favFlag)
            SortOption.ARTIST_ASC -> songDao.observeArtistAsc(hasQuery, pattern, favFlag)
            SortOption.ALBUM_ASC -> songDao.observeAlbumAsc(hasQuery, pattern, favFlag)
            SortOption.YEAR_DESC -> songDao.observeYearDesc(hasQuery, pattern, favFlag)
            SortOption.YEAR_ASC -> songDao.observeYearAsc(hasQuery, pattern, favFlag)
        }
    }

    /**
     * Queries MediaStore on [Dispatchers.IO] for MP3, FLAC, AAC/M4A, WAV, OGG, Opus, and AMR/3GP
     * audio files and syncs into Room in 500-row batches while preserving user Favorites.
     */
    suspend fun syncLibrary(): Result<Int> = withContext(Dispatchers.IO) {
        if (!syncMutex.tryLock()) {
            return@withContext Result.success(_syncState.value.scannedCount)
        }
        try {
            _syncState.value = LibrarySyncState(isSyncing = true, scannedCount = 0, lastError = null)

            val existingFavorites = songDao.getFavoriteIds().toHashSet()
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
                MediaStore.Audio.Media.SIZE,
                MediaStore.Audio.Media.MIME_TYPE,
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.IS_MUSIC,
                MediaStore.Audio.Media.IS_RINGTONE,
                MediaStore.Audio.Media.IS_NOTIFICATION,
                MediaStore.Audio.Media.IS_ALARM,
            )

            val selection = "${MediaStore.Audio.Media.DURATION} > 0 AND ${MediaStore.Audio.Media.SIZE} > 0"
            val sortOrder = "${MediaStore.Audio.Media._ID} ASC"

            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val yearCol = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)
                val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val modifiedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val displayNameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val isMusicCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_MUSIC)
                val isRingtoneCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_RINGTONE)
                val isNotificationCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_NOTIFICATION)
                val isAlarmCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_ALARM)

                if (idCol < 0) return@use

                while (cursor.moveToNext()) {
                    try {
                        if (cursor.isNull(idCol)) continue
                        val id = cursor.getLong(idCol)
                        if (id <= 0L) continue

                        val durationMs = if (durationCol >= 0 && !cursor.isNull(durationCol)) cursor.getLong(durationCol) else 0L
                        val sizeBytes = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 1L
                        val mimeType = if (mimeCol >= 0 && !cursor.isNull(mimeCol)) cursor.getString(mimeCol) else null
                        val displayName = if (displayNameCol >= 0 && !cursor.isNull(displayNameCol)) cursor.getString(displayNameCol) else null
                        val isMusic = if (isMusicCol >= 0 && !cursor.isNull(isMusicCol)) cursor.getInt(isMusicCol) else 1
                        val isRingtone = if (isRingtoneCol >= 0 && !cursor.isNull(isRingtoneCol)) cursor.getInt(isRingtoneCol) else 0
                        val isNotification = if (isNotificationCol >= 0 && !cursor.isNull(isNotificationCol)) cursor.getInt(isNotificationCol) else 0
                        val isAlarm = if (isAlarmCol >= 0 && !cursor.isNull(isAlarmCol)) cursor.getInt(isAlarmCol) else 0

                        if (!isSupportedAudioFile(
                                isMusic = isMusic,
                                isRingtone = isRingtone,
                                isNotification = isNotification,
                                isAlarm = isAlarm,
                                mimeType = mimeType,
                                displayName = displayName,
                                sizeBytes = sizeBytes,
                                durationMs = durationMs,
                            )
                        ) {
                            continue
                        }

                        val contentUri = ContentUris.withAppendedId(
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                            id,
                        ).toString()

                        val rawTitle = if (titleCol >= 0 && !cursor.isNull(titleCol)) cursor.getString(titleCol) else displayName
                        val rawArtist = if (artistCol >= 0 && !cursor.isNull(artistCol)) cursor.getString(artistCol) else null
                        val rawAlbum = if (albumCol >= 0 && !cursor.isNull(albumCol)) cursor.getString(albumCol) else null
                        val rawYear = if (yearCol >= 0 && !cursor.isNull(yearCol)) cursor.getInt(yearCol) else 0
                        val rawAlbumId = if (albumIdCol >= 0 && !cursor.isNull(albumIdCol)) cursor.getLong(albumIdCol) else 0L
                        val rawModified = if (modifiedCol >= 0 && !cursor.isNull(modifiedCol)) cursor.getLong(modifiedCol) else 0L

                        val entity = normalizeSongEntity(
                            id = id,
                            contentUri = contentUri,
                            rawTitle = rawTitle,
                            rawArtist = rawArtist,
                            rawAlbum = rawAlbum,
                            rawYear = rawYear,
                            rawDurationMs = durationMs,
                            albumId = rawAlbumId,
                            dateModified = rawModified,
                            isFavorite = id in existingFavorites,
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
                    } catch (_: Throwable) {
                        // Gracefully skip individual corrupted MediaStore rows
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
        } finally {
            syncMutex.unlock()
        }
    }

    companion object {
        const val BATCH_SIZE = 500

        private val SUPPORTED_EXTENSIONS = setOf(
            "mp3", "flac", "m4a", "aac", "wav", "ogg", "opus", "amr", "3gp", "3ga",
        )

        private val SUPPORTED_MIME_TYPES = setOf(
            "audio/mpeg",
            "audio/mp3",
            "audio/flac",
            "audio/x-flac",
            "audio/mp4",
            "audio/m4a",
            "audio/x-m4a",
            "audio/aac",
            "audio/x-aac",
            "audio/wav",
            "audio/x-wav",
            "audio/vnd.wave",
            "audio/ogg",
            "application/ogg",
            "audio/opus",
            "audio/amr",
            "audio/amr-wb",
            "audio/3gpp",
            "audio/3gpp2",
        )

        fun buildLikePattern(query: String): String {
            val escaped = query
                .trim()
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
            return "%$escaped%"
        }

        fun isSupportedAudioFile(
            isMusic: Int,
            isRingtone: Int,
            isNotification: Int,
            isAlarm: Int,
            mimeType: String?,
            displayName: String?,
            sizeBytes: Long,
            durationMs: Long,
        ): Boolean {
            if (sizeBytes <= 0L || durationMs <= 0L) return false
            val isSystemTone = isRingtone != 0 || isNotification != 0 || isAlarm != 0
            if (isSystemTone && isMusic == 0) return false

            val normalizedMime = mimeType?.trim()?.lowercase()
            val extension = displayName?.substringAfterLast('.', "")?.trim()?.lowercase()

            return isMusic != 0 ||
                (extension != null && extension in SUPPORTED_EXTENSIONS) ||
                (normalizedMime != null && (normalizedMime in SUPPORTED_MIME_TYPES || normalizedMime.startsWith("audio/")))
        }

        fun normalizeSongEntity(
            id: Long,
            contentUri: String,
            rawTitle: String?,
            rawArtist: String?,
            rawAlbum: String?,
            rawYear: Int,
            rawDurationMs: Long,
            albumId: Long,
            dateModified: Long,
            isFavorite: Boolean = false,
        ): SongEntity {
            val cleanTitle = rawTitle?.trim().orEmpty()
            val cleanArtist = rawArtist?.trim().orEmpty()
            val cleanAlbum = rawAlbum?.trim().orEmpty()
            val safeUri = if (UriSecurity.isSafeLocalContentUri(contentUri)) {
                contentUri.trim()
            } else {
                ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString()
            }

            return SongEntity(
                id = id,
                contentUri = safeUri,
                title = cleanTitle.ifEmpty { "Unknown Track" },
                artist = if (cleanArtist.isEmpty() || cleanArtist.equals("<unknown>", ignoreCase = true)) {
                    "Unknown Artist"
                } else {
                    cleanArtist
                },
                album = if (cleanAlbum.isEmpty() || cleanAlbum.equals("<unknown>", ignoreCase = true)) {
                    "Unknown Album"
                } else {
                    cleanAlbum
                },
                year = rawYear.coerceAtLeast(0),
                durationMs = rawDurationMs.coerceAtLeast(0L),
                albumId = albumId.coerceAtLeast(0L),
                dateModified = dateModified.coerceAtLeast(0L),
                isFavorite = isFavorite,
            )
        }
    }
}
