package com.satish.musicplayer

import com.satish.musicplayer.playback.QueueNavigation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueNavigationTest {

    @Test
    fun `empty queue returns safe nulls and empty preview range`() {
        assertNull(QueueNavigation.firstIndex(0))
        assertNull(QueueNavigation.lastIndex(0))
        assertFalse(QueueNavigation.canRemoveAt(0, 0))
        assertNull(QueueNavigation.nextIndexAfterRemoval(0, 0))
        assertTrue(QueueNavigation.previewRange(0, 0).isEmpty())
    }

    @Test
    fun `single item queue handles first, last, and removal safely`() {
        assertEquals(0, QueueNavigation.firstIndex(1))
        assertEquals(0, QueueNavigation.lastIndex(1))
        assertTrue(QueueNavigation.canRemoveAt(0, 1))
        assertFalse(QueueNavigation.canRemoveAt(1, 1))
        assertFalse(QueueNavigation.canRemoveAt(-1, 1))
        assertNull(QueueNavigation.nextIndexAfterRemoval(0, 1))
        assertEquals(0..0, QueueNavigation.previewRange(0, 1))
    }

    @Test
    fun `7500 item queue navigates first, last, and removals without out of bounds`() {
        val size = 7500
        assertEquals(0, QueueNavigation.firstIndex(size))
        assertEquals(7499, QueueNavigation.lastIndex(size))

        // Removing first track advances to next item (now index 0)
        assertEquals(0, QueueNavigation.nextIndexAfterRemoval(0, size))

        // Removing middle track stays on same index (next item slides in)
        assertEquals(3750, QueueNavigation.nextIndexAfterRemoval(3750, size))

        // Removing last track clamps cleanly to new last index (7498)
        assertEquals(7498, QueueNavigation.nextIndexAfterRemoval(7499, size))

        // Invalid indices are rejected
        assertFalse(QueueNavigation.canRemoveAt(-1, size))
        assertFalse(QueueNavigation.canRemoveAt(size, size))
        assertNull(QueueNavigation.nextIndexAfterRemoval(size, size))

        // Preview window clamps cleanly at queue start and end
        assertEquals(0..75, QueueNavigation.previewRange(0, size))
        assertEquals(7474..7499, QueueNavigation.previewRange(7499, size))
    }
}
