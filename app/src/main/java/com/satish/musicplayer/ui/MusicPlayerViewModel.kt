package com.satish.musicplayer.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.satish.musicplayer.MusicPlayerApp
import com.satish.musicplayer.data.db.SongEntity
import com.satish.musicplayer.data.db.SortOption
import com.satish.musicplayer.data.repository.LibrarySyncState
import com.satish.musicplayer.playback.EqualizerUiState
import com.satish.musicplayer.playback.PlaybackUiState
import com.satish.musicplayer.playback.QueueTrackInfo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class MusicPlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MusicPlayerApp
    private val repository = app.repository
    private val playbackManager = app.playbackManager
    private val equalizerController = app.equalizerController

    private var hasSyncedOnLaunch = false

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortOption = MutableStateFlow(SortOption.TITLE_ASC)
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val _favoritesOnly = MutableStateFlow(false)
    val favoritesOnly: StateFlow<Boolean> = _favoritesOnly.asStateFlow()

    val songs: StateFlow<List<SongEntity>> = combine(
        _searchQuery.debounce(120L),
        _sortOption,
        _favoritesOnly,
    ) { query, sort, favOnly -> Triple(query, sort, favOnly) }
        .flatMapLatest { (query, sort, favOnly) ->
            repository.observeSongs(query, sort, favOnly)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    val totalSongCount: StateFlow<Int> = repository.observeTotalCount()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = 0,
        )

    val favoriteCount: StateFlow<Int> = repository.observeFavoriteCount()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = 0,
        )

    val syncState: StateFlow<LibrarySyncState> = repository.syncState
    val playbackState: StateFlow<PlaybackUiState> = playbackManager.playbackState
    val queuePreview: StateFlow<List<QueueTrackInfo>> = playbackManager.queuePreview
    val equalizerState: StateFlow<EqualizerUiState> = equalizerController.state

    val isCurrentFavorite: StateFlow<Boolean> = playbackState
        .map { it.currentMediaId }
        .distinctUntilChanged()
        .flatMapLatest { mediaId ->
            if (mediaId == null) {
                flowOf(false)
            } else {
                repository.observeIsFavorite(mediaId).map { it == true }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = false,
        )

    fun onAudioPermissionGranted() {
        playbackManager.connect()
        if (!hasSyncedOnLaunch) {
            hasSyncedOnLaunch = true
            viewModelScope.launch {
                repository.syncLibrary()
            }
        }
    }

    fun rescanLibrary() {
        viewModelScope.launch {
            repository.syncLibrary()
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateSortOption(option: SortOption) {
        _sortOption.value = option
    }

    fun setFavoritesOnly(enabled: Boolean) {
        _favoritesOnly.value = enabled
    }

    fun toggleSongFavorite(songId: Long, currentlyFavorite: Boolean) {
        viewModelScope.launch {
            repository.setFavorite(songId, !currentlyFavorite)
        }
    }

    fun toggleCurrentFavorite() {
        val currentId = playbackState.value.currentMediaId ?: return
        val currentlyFav = isCurrentFavorite.value
        viewModelScope.launch {
            repository.setFavorite(currentId, !currentlyFav)
        }
    }

    fun playSongFromLibrary(index: Int) {
        val currentList = songs.value
        if (currentList.isEmpty()) return
        playbackManager.playQueue(currentList, index)
    }

    fun playAllFromStart() {
        val currentList = songs.value
        if (currentList.isEmpty()) return
        playbackManager.playQueue(currentList, 0)
    }

    fun togglePlayPause() = playbackManager.togglePlayPause()
    fun seekToNext() = playbackManager.seekToNext()
    fun seekToPrevious() = playbackManager.seekToPrevious()
    fun fastForwardStep() = playbackManager.seekBy(HOLD_SEEK_STEP_MS)
    fun rewindStep() = playbackManager.seekBy(-HOLD_SEEK_STEP_MS)
    fun seekToFirst() = playbackManager.seekToFirst()
    fun seekToLast() = playbackManager.seekToLast()
    fun seekToPosition(positionMs: Long) = playbackManager.seekToPosition(positionMs)
    fun toggleShuffle() = playbackManager.toggleShuffle()
    fun cycleRepeatMode() = playbackManager.cycleRepeatMode()
    fun seekToQueueIndex(index: Int) = playbackManager.seekToQueueIndex(index)
    fun removeFromQueueAt(index: Int) = playbackManager.removeFromQueueAt(index)

    fun setEqualizerEnabled(enabled: Boolean) = equalizerController.setEnabled(enabled)
    fun selectEqualizerPreset(index: Int) = equalizerController.selectPreset(index)
    fun setEqualizerBandLevel(bandIndex: Short, levelMb: Short) =
        equalizerController.setBandLevel(bandIndex, levelMb)

    fun resetEqualizerFlat() = equalizerController.resetFlat()

    companion object {
        const val HOLD_SEEK_STEP_MS = 5_000L
    }
}
