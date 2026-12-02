package com.satish.musicplayer.playback

import androidx.media3.common.MediaItem

/**
 * In-process handoff buffer for large queues (7,000+ tracks) so [MediaController] never needs to
 * serialize thousands of [MediaItem]s across a single Binder IPC transaction.
 */
object PlaybackQueueBridge {

    data class PendingQueue(
        val items: List<MediaItem>,
        val startIndex: Int,
    )

    @Volatile
    private var pendingQueue: PendingQueue? = null

    fun stage(items: List<MediaItem>, startIndex: Int) {
        pendingQueue = PendingQueue(
            items = items,
            startIndex = startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)),
        )
    }

    fun consume(): PendingQueue? {
        val current = pendingQueue
        pendingQueue = null
        return current
    }
}
