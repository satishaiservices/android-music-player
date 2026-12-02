package com.satish.musicplayer

import com.satish.musicplayer.playback.QueueNavigation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QueueNavigationTest {

    @Test
    fun `empty queue returns safe nulls and empty preview range`() {
        assertNull(QueueNavigation.firstIndex(0))
        assertNull(QueueNavigation.lastIndex(0))
        assertFalse(QueueNavigation.canRemoveAt(0, 0))
        assertNull(QueueNavigation.nextIndexAfterRemoval(0, 0))
        assertTrue(QueueNavigation.previewRange(0, 0).isEmpty())
        assertEquals(0, QueueNavigation.buildShuffledOrder(0).size)
    }

    @Test
    fun `single item queue handles first, last, shuffle, and removal safely`() {
        assertEquals(0, QueueNavigation.firstIndex(1))
        assertEquals(0, QueueNavigation.lastIndex(1))
        assertTrue(QueueNavigation.canRemoveAt(0, 1))
        assertFalse(QueueNavigation.canRemoveAt(1, 1))
        assertFalse(QueueNavigation.canRemoveAt(-1, 1))
        assertNull(QueueNavigation.nextIndexAfterRemoval(0, 1))
        assertEquals(0..0, QueueNavigation.previewRange(0, 1))
        assertEquals(listOf(0), QueueNavigation.buildShuffledOrder(1, 0).toList())
    }

    @Test
    fun `7500 item queue navigates first, last, and shuffle permutation without out of bounds`() {
        val size = 7500
        assertEquals(0, QueueNavigation.firstIndex(size))
        assertEquals(7499, QueueNavigation.lastIndex(size))

        assertEquals(0, QueueNavigation.nextIndexAfterRemoval(0, size))
        assertEquals(3750, QueueNavigation.nextIndexAfterRemoval(3750, size))
        assertEquals(7498, QueueNavigation.nextIndexAfterRemoval(7499, size))

        assertFalse(QueueNavigation.canRemoveAt(-1, size))
        assertFalse(QueueNavigation.canRemoveAt(size, size))
        assertNull(QueueNavigation.nextIndexAfterRemoval(size, size))

        assertEquals(0..75, QueueNavigation.previewRange(0, size))
        assertEquals(7474..7499, QueueNavigation.previewRange(7499, size))

        // Verify shuffle order across 7,500 tracks keeps currentIndex first and permutes all indices
        val shuffled = QueueNavigation.buildShuffledOrder(
            queueSize = size,
            currentIndex = 123,
            random = Random(42),
        )
        assertEquals(size, shuffled.size)
        assertEquals(123, shuffled[0])
        assertEquals(size, shuffled.toSet().size)
        assertTrue(shuffled.all { it in 0 until size })
        assertNotEquals((0 until size).toList(), shuffled.toList())
    }

    @Test
    fun `fast forward and rewind clamping stays within 0 and track duration`() {
        val duration = 180_000L

        // Rewind near start clamps at 0L
        assertEquals(0L, QueueNavigation.clampSeekPosition(2_000L, -5_000L, duration))
        assertEquals(0L, QueueNavigation.clampSeekPosition(0L, -5_000L, duration))

        // Normal step within track bounds
        assertEquals(15_000L, QueueNavigation.clampSeekPosition(10_000L, +5_000L, duration))
        assertEquals(5_000L, QueueNavigation.clampSeekPosition(10_000L, -5_000L, duration))

        // Fast-forward near end clamps at track duration
        assertEquals(duration, QueueNavigation.clampSeekPosition(177_500L, +5_000L, duration))
        assertEquals(duration, QueueNavigation.clampSeekPosition(duration, +5_000L, duration))

        // Unknown/zero duration still prevents negative seeks
        assertEquals(0L, QueueNavigation.clampSeekPosition(1_000L, -5_000L, 0L))
    }
}
