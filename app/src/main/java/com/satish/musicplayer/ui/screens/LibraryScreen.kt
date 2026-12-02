package com.satish.musicplayer.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.satish.musicplayer.data.db.SongEntity
import com.satish.musicplayer.data.db.SortOption
import com.satish.musicplayer.data.repository.LibrarySyncState
import com.satish.musicplayer.playback.PlaybackUiState
import com.satish.musicplayer.ui.components.AlbumArtThumbnail
import com.satish.musicplayer.ui.components.AlphabetFastScroller
import com.satish.musicplayer.ui.components.MiniPlayerBar
import com.satish.musicplayer.ui.theme.GoldenStar
import com.satish.musicplayer.ui.util.formatDuration

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    songs: List<SongEntity>,
    totalSongCount: Int,
    favoriteCount: Int,
    favoritesOnly: Boolean,
    searchQuery: String,
    sortOption: SortOption,
    syncState: LibrarySyncState,
    playbackState: PlaybackUiState,
    isCurrentFavorite: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onSortOptionChange: (SortOption) -> Unit,
    onFavoritesFilterChange: (Boolean) -> Unit,
    onToggleSongFavorite: (Long, Boolean) -> Unit,
    onToggleCurrentFavorite: () -> Unit,
    onRescanClick: () -> Unit,
    onPlaySongAtIndex: (Int) -> Unit,
    onPlayAll: () -> Unit,
    onOpenNowPlaying: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenAbout: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onRewindStep: () -> Unit,
    onNext: () -> Unit,
    onFastForwardStep: () -> Unit,
) {
    val listState = rememberLazyListState()
    var sortMenuExpanded by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Raga",
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (syncState.isSyncing) {
                                "Scanning library… (${syncState.scannedCount} found)"
                            } else {
                                "$totalSongCount tracks • Local storage"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenEqualizer) {
                        Icon(
                            imageVector = Icons.Rounded.Equalizer,
                            contentDescription = "Open Equalizer",
                        )
                    }
                    IconButton(
                        onClick = onRescanClick,
                        enabled = !syncState.isSyncing,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Rescan Library",
                        )
                    }
                    IconButton(onClick = onOpenAbout) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "About Raga",
                        )
                    }
                },
            )
        },
        bottomBar = {
            MiniPlayerBar(
                playbackState = playbackState,
                isFavorite = isCurrentFavorite,
                onOpenNowPlaying = onOpenNowPlaying,
                onToggleFavorite = onToggleCurrentFavorite,
                onTogglePlayPause = onTogglePlayPause,
                onPrevious = onPrevious,
                onRewindStep = onRewindStep,
                onNext = onNext,
                onFastForwardStep = onFastForwardStep,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (syncState.isSyncing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Search title, artist, or album…") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            // Library Filter Row: All Songs vs Favorites
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = !favoritesOnly,
                    onClick = { onFavoritesFilterChange(false) },
                    label = { Text("All ($totalSongCount)") },
                )

                FilterChip(
                    selected = favoritesOnly,
                    onClick = { onFavoritesFilterChange(true) },
                    label = { Text("Favorites ($favoriteCount)") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = if (favoritesOnly) GoldenStar else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )
            }

            // Sort Selector & Play All Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    FilterChip(
                        selected = true,
                        onClick = { sortMenuExpanded = true },
                        label = { Text(sortOption.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false },
                    ) {
                        SortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                trailingIcon = {
                                    if (option == sortOption) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                        )
                                    }
                                },
                                onClick = {
                                    sortMenuExpanded = false
                                    onSortOptionChange(option)
                                },
                            )
                        }
                    }
                }

                if (songs.isNotEmpty()) {
                    Button(
                        onClick = onPlayAll,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Play (${songs.size})")
                    }
                }
            }

            if (syncState.lastError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        text = syncState.lastError,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            if (songs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = if (favoritesOnly) Icons.Rounded.StarBorder else Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = if (favoritesOnly) GoldenStar else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(56.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = when {
                                syncState.isSyncing -> "Scanning your local audio files…"
                                favoritesOnly && searchQuery.isBlank() -> "No favorite songs yet — tap the Star on any track"
                                searchQuery.isNotBlank() -> "No tracks match \"$searchQuery\""
                                else -> "No local music files found on this device"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        if (!syncState.isSyncing && !favoritesOnly && searchQuery.isBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(onClick = onRescanClick) {
                                Text("Rescan Library")
                            }
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(
                            start = 8.dp,
                            end = if (songs.size >= 25) 34.dp else 8.dp,
                            top = 4.dp,
                            bottom = 16.dp,
                        ),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(
                            items = songs,
                            key = { _, song -> song.id },
                            contentType = { _, _ -> "song_row" },
                        ) { index, song ->
                            SongListRow(
                                song = song,
                                isPlayingCurrent = playbackState.currentMediaId == song.id,
                                onClick = { onPlaySongAtIndex(index) },
                                onToggleFavorite = { onToggleSongFavorite(song.id, song.isFavorite) },
                            )
                        }
                    }

                    AlphabetFastScroller(
                        songs = songs,
                        sortOption = sortOption,
                        listState = listState,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SongListRow(
    song: SongEntity,
    isPlayingCurrent: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val subtitle = buildString {
        append(song.artist)
        append(" • ")
        append(song.album)
        if (song.year > 0) {
            append(" (${song.year})")
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AlbumArtThumbnail(
            artworkUri = song.albumArtUri,
            contentDescription = song.album,
            size = 50.dp,
            cornerRadius = 10.dp,
            maxDecodeSizePx = 128,
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isPlayingCurrent) FontWeight.Bold else FontWeight.Medium,
                color = if (isPlayingCurrent) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.width(4.dp))

        Text(
            text = formatDuration(song.durationMs),
            style = MaterialTheme.typography.labelMedium,
            color = if (isPlayingCurrent) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )

        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier.size(38.dp),
        ) {
            Icon(
                imageVector = if (song.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = if (song.isFavorite) "Remove favorite" else "Mark favorite",
                tint = if (song.isFavorite) GoldenStar else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
