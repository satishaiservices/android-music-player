package com.satish.musicplayer.playback

import kotlin.random.Random

/**
 * Pure, boundary-safe queue index, seek clamping, and shuffle order helpers used by
 * [PlaybackManager] and verified across empty, single-item, and 7,500+ item queues.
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

    /**
     * Clamps relative fast-forward / rewind deltas safely between 0L and [durationMs].
     */
    fun clampSeekPosition(
        currentPositionMs: Long,
        deltaMs: Long,
        durationMs: Long,
    ): Long {
        val base = currentPositionMs.coerceAtLeast(0L)
        val rawTarget = base + deltaMs
        return if (durationMs > 0L) {
            rawTarget.coerceIn(0L, durationMs)
        } else {
            rawTarget.coerceAtLeast(0L)
        }
    }

    /**
     * Generates a valid shuffled index permutation for [queueSize] tracks without duplicates
     * or out-of-bounds indices, placing [currentIndex] first when valid.
     */
    fun buildShuffledOrder(
        queueSize: Int,
        currentIndex: Int = 0,
        random: Random = Random.Default,
    ): IntArray {
        if (queueSize <= 0) return IntArray(0)
        if (queueSize == 1) return intArrayOf(0)

        val safeCurrent = currentIndex.coerceIn(0, queueSize - 1)
        val remaining = IntArray(queueSize - 1)
        var writeIdx = 0
        for (i in 0 until queueSize) {
            if (i != safeCurrent) {
                remaining[writeIdx++] = i
            }
        }
        // Fisher-Yates shuffle on remaining indices
        for (i in remaining.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = remaining[i]
            remaining[i] = remaining[j]
            remaining[j] = tmp
        }

        val result = IntArray(queueSize)
        result[0] = safeCurrent
        remaining.copyInto(result, destinationOffset = 1)
        return result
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
