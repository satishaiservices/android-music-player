package com.satish.musicplayer.data.db

enum class SortOption(val label: String) {
    TITLE_ASC("Title (A–Z)"),
    TITLE_DESC("Title (Z–A)"),
    ARTIST_ASC("Artist (A–Z)"),
    ALBUM_ASC("Album (A–Z)"),
    YEAR_DESC("Release Year (Newest)"),
    YEAR_ASC("Release Year (Oldest)"),
}
