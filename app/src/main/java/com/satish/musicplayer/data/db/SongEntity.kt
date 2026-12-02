package com.satish.musicplayer.data.db

import android.content.ContentUris
import android.net.Uri
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "songs",
    indices = [
        Index(value = ["title"]),
        Index(value = ["artist"]),
        Index(value = ["album"]),
        Index(value = ["year"]),
        Index(value = ["isFavorite"]),
    ],
)
data class SongEntity(
    @PrimaryKey val id: Long,
    val contentUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val year: Int,
    val durationMs: Long,
    val albumId: Long,
    val dateModified: Long,
    @ColumnInfo(defaultValue = "0") val isFavorite: Boolean = false,
) {
    val albumArtUri: Uri
        get() = ContentUris.withAppendedId(ALBUM_ART_BASE_URI, albumId)

    companion object {
        private val ALBUM_ART_BASE_URI: Uri =
            Uri.parse("content://media/external/audio/albumart")
    }
}
