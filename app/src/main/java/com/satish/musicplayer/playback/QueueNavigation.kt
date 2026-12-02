package com.satish.musicplayer.playback

/**
 * Pure, boundary-safe queue index math used by [PlaybackManager] and verified by unit tests
 * across empty, single-item, and 7,500+ item queues.
 */
object QueueNavigation {

    fun firstIndex(queueSize: Int): Int? = if (queueSize > 0) 0 else null

    fun lastIndex(queueSize: Int): Int? = if (queueSize > 0) queueSize - 1 else null

    fun canRemoveAt(index: Int, queueSize: Int): Boolean {
        return queueSize > 0 && index in 0 until queueSize
    }

    /**
     * Computes the resulting active index after removing [removedIndex] from a queue of
     * [previousSize] items, or null if the queue becomes empty.
     */
    fun nextIndexAfterRemoval(removedIndex: Int, previousSize: Int): Int? {
        if (!canRemoveAt(removedIndex, previousSize)) return null
        val newSize = previousSize - 1
        if (newSize <= 0) return null
        return removedIndex.coerceAtMost(newSize - 1)
    }

    fun previewRange(
        currentIndex: Int,
        queueSize: Int,
        beforeCount: Int = 25,
        afterCount: Int = 75,
    ): IntRange {
        if (queueSize <= 0) return IntRange.EMPTY
        val safeCurrent = currentIndex.coerceIn(0, queueSize - 1)
        val start = (safeCurrent - beforeCount).coerceAtLeast(0)
        val end = (safeCurrent + afterCount).coerceAtMost(queueSize - 1)
        return start..end
    }
}
