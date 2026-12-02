package com.satish.musicplayer.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.satish.musicplayer.data.db.SongEntity
import com.satish.musicplayer.data.security.UriSecurity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class QueueTrackInfo(
    val queueIndex: Int,
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUri: Uri?,
)

data class PlaybackUiState(
    val isConnected: Boolean = false,
    val isPlaying: Boolean = false,
    val currentMediaId: Long? = null,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val artworkUri: Uri? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val currentIndex: Int = 0,
    val queueSize: Int = 0,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
)

class PlaybackManager(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var progressJob: Job? = null

    private val _playbackState = MutableStateFlow(PlaybackUiState())
    val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

    private val _queuePreview = MutableStateFlow<List<QueueTrackInfo>>(emptyList())
    val queuePreview: StateFlow<List<QueueTrackInfo>> = _queuePreview.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncFromPlayer(player)
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _playbackState.value = _playbackState.value.copy(shuffleEnabled = shuffleModeEnabled)
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _playbackState.value = _playbackState.value.copy(repeatMode = repeatMode)
        }
    }

    fun connect() {
        if (controller != null || controllerFuture != null) return
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                try {
                    val mediaController = future.get()
                    controller = mediaController
                    mediaController.addListener(playerListener)
                    syncFromPlayer(mediaController)
                } catch (_: Throwable) {
                    controllerFuture = null
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    fun disconnect() {
        progressJob?.cancel()
        progressJob = null
        controller?.removeListener(playerListener)
        controller = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
    }

    fun playQueue(songs: List<SongEntity>, startIndex: Int) {
        if (songs.isEmpty()) return
        scope.launch {
            val mediaItems = withContext(Dispatchers.Default) {
                songs.mapNotNull { it.toSafeMediaItem() }
            }
            if (mediaItems.isEmpty()) return@launch
            val safeIndex = startIndex.coerceIn(0, mediaItems.lastIndex)
            val mediaController = ensureConnected() ?: return@launch

            PlaybackQueueBridge.stage(mediaItems, safeIndex)
            mediaController.sendCustomCommand(
                SessionCommand(PlaybackService.COMMAND_LOAD_QUEUE, Bundle.EMPTY),
                Bundle.EMPTY,
            )
        }
    }

    fun togglePlayPause() {
        val mediaController = controller ?: return
        if (mediaController.isPlaying) {
            mediaController.pause()
        } else {
            if (mediaController.playbackState == Player.STATE_IDLE && mediaController.mediaItemCount > 0) {
                mediaController.prepare()
            }
            mediaController.play()
        }
    }

    fun seekToNext() {
        controller?.seekToNextMediaItem()
    }

    fun seekToPrevious() {
        controller?.seekToPreviousMediaItem()
    }

    fun seekToFirst() {
        val mediaController = controller ?: return
        val targetIndex = QueueNavigation.firstIndex(mediaController.mediaItemCount) ?: return
        if (mediaController.playbackState == Player.STATE_IDLE) {
            mediaController.prepare()
        }
        mediaController.seekTo(targetIndex, 0L)
    }

    fun seekToLast() {
        val mediaController = controller ?: return
        val targetIndex = QueueNavigation.lastIndex(mediaController.mediaItemCount) ?: return
        if (mediaController.playbackState == Player.STATE_IDLE) {
            mediaController.prepare()
        }
        mediaController.seekTo(targetIndex, 0L)
    }

    fun seekToQueueIndex(index: Int) {
        val mediaController = controller ?: return
        if (QueueNavigation.canRemoveAt(index, mediaController.mediaItemCount)) {
            mediaController.seekTo(index, 0L)
            if (!mediaController.isPlaying) {
                mediaController.play()
            }
        }
    }

    fun removeFromQueueAt(index: Int) {
        val mediaController = controller ?: return
        if (QueueNavigation.canRemoveAt(index, mediaController.mediaItemCount)) {
            mediaController.removeMediaItem(index)
        }
    }

    fun seekToPosition(positionMs: Long) {
        val mediaController = controller ?: return
        val duration = mediaController.duration.takeIf { it > 0L } ?: 0L
        val clamped = QueueNavigation.clampSeekPosition(0L, positionMs, duration)
        mediaController.seekTo(clamped)
        _playbackState.value = _playbackState.value.copy(positionMs = clamped)
    }

    fun seekBy(deltaMs: Long) {
        val mediaController = controller ?: return
        val duration = mediaController.duration.takeIf { it > 0L } ?: 0L
        val current = mediaController.currentPosition.coerceAtLeast(0L)
        val target = QueueNavigation.clampSeekPosition(current, deltaMs, duration)
        mediaController.seekTo(target)
        _playbackState.value = _playbackState.value.copy(positionMs = target)
    }

    fun toggleShuffle() {
        val mediaController = controller ?: return
        val nextShuffle = !mediaController.shuffleModeEnabled
        mediaController.shuffleModeEnabled = nextShuffle
        _playbackState.value = _playbackState.value.copy(shuffleEnabled = nextShuffle)
    }

    fun cycleRepeatMode() {
        val mediaController = controller ?: return
        val nextRepeat = when (mediaController.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        mediaController.repeatMode = nextRepeat
        _playbackState.value = _playbackState.value.copy(repeatMode = nextRepeat)
    }

    private suspend fun ensureConnected(): MediaController? {
        controller?.let { return it }
        val existingFuture = controllerFuture ?: run {
            connect()
            controllerFuture
        }
        return try {
            existingFuture?.await()
        } catch (_: Throwable) {
            null
        }
    }

    private fun syncFromPlayer(player: Player) {
        val item = player.currentMediaItem
        val metadata = item?.mediaMetadata
        val duration = player.duration.takeIf { it > 0L } ?: 0L
        val rawPosition = player.currentPosition.coerceAtLeast(0L)
        val position = if (duration > 0L) rawPosition.coerceAtMost(duration) else rawPosition
        val mediaId = item?.mediaId?.toLongOrNull()

        _playbackState.value = PlaybackUiState(
            isConnected = true,
            isPlaying = player.isPlaying,
            currentMediaId = mediaId,
            title = metadata?.title?.toString().orEmpty(),
            artist = metadata?.artist?.toString().orEmpty(),
            album = metadata?.albumTitle?.toString().orEmpty(),
            artworkUri = metadata?.artworkUri,
            positionMs = position,
            durationMs = duration,
            currentIndex = player.currentMediaItemIndex.coerceAtLeast(0),
            queueSize = player.mediaItemCount,
            shuffleEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
        )

        updateQueuePreview(player)
        updateProgressTicker(player)
    }

    private fun updateQueuePreview(player: Player) {
        val count = player.mediaItemCount
        val range = QueueNavigation.previewRange(player.currentMediaItemIndex, count)
        if (range.isEmpty()) {
            _queuePreview.value = emptyList()
            return
        }

        val preview = buildList(range.last - range.first + 1) {
            for (i in range) {
                val mediaItem = player.getMediaItemAt(i)
                val meta = mediaItem.mediaMetadata
                add(
                    QueueTrackInfo(
                        queueIndex = i,
                        id = mediaItem.mediaId.toLongOrNull() ?: i.toLong(),
                        title = meta.title?.toString().orEmpty().ifBlank { "Unknown Track" },
                        artist = meta.artist?.toString().orEmpty().ifBlank { "Unknown Artist" },
                        album = meta.albumTitle?.toString().orEmpty(),
                        artworkUri = meta.artworkUri,
                    )
                )
            }
        }
        _queuePreview.value = preview
    }

    private fun updateProgressTicker(player: Player) {
        progressJob?.cancel()
        if (!player.isPlaying) return
        progressJob = scope.launch {
            while (isActive) {
                val active = controller ?: break
                if (!active.isPlaying) break
                val duration = active.duration.takeIf { it > 0L } ?: 0L
                val position = active.currentPosition.coerceAtLeast(0L)
                _playbackState.value = _playbackState.value.copy(
                    positionMs = if (duration > 0L) position.coerceAtMost(duration) else position,
                    durationMs = duration,
                )
                delay(350L)
            }
        }
    }

    private fun SongEntity.toSafeMediaItem(): MediaItem? {
        val safeUri = UriSecurity.safeParseMediaUri(contentUri) ?: return null
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(albumArtUri)
            .build()

        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(safeUri)
            .setMediaMetadata(metadata)
            .build()
    }

    private suspend fun <T> ListenableFuture<T>.await(): T {
        return suspendCancellableCoroutine { continuation ->
            addListener(
                {
                    try {
                        continuation.resume(get())
                    } catch (t: Throwable) {
                        continuation.resumeWithException(t)
                    }
                },
                ContextCompat.getMainExecutor(appContext),
            )
        }
    }
}
