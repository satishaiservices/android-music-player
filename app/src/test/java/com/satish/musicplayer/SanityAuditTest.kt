package com.satish.musicplayer

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.satish.musicplayer.data.repository.MediaStoreRepository
import com.satish.musicplayer.playback.EqualizerController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SanityAuditTest {

    @Test
    fun `app label resource is branded Raga`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Raga", context.getString(R.string.app_name))
    }

    @Test
    fun `malformed or null MediaStore metadata normalizes safely`() {
        val normalized = MediaStoreRepository.normalizeSongEntity(
            id = 42L,
            contentUri = "",
            rawTitle = "   ",
            rawArtist = "<unknown>",
            rawAlbum = null,
            rawYear = -1999,
            rawDurationMs = -500L,
            albumId = -1L,
            dateModified = -10L,
        )

        assertEquals(42L, normalized.id)
        assertEquals("content://media/external/audio/media/42", normalized.contentUri)
        assertEquals("Unknown Track", normalized.title)
        assertEquals("Unknown Artist", normalized.artist)
        assertEquals("Unknown Album", normalized.album)
        assertEquals(0, normalized.year)
        assertEquals(0L, normalized.durationMs)
        assertEquals(0L, normalized.albumId)
        assertEquals(0L, normalized.dateModified)
    }

    @Test
    fun `equalizer controller fails gracefully when audio hardware effect is unavailable`() {
        val controller = EqualizerController()
        // Session 0 is ignored safely
        controller.attachToAudioSession(0)
        assertFalse(controller.state.value.isSupported)

        // Unsupported or synthetic session IDs in JVM/older hardware must never throw
        controller.attachToAudioSession(12345)
        controller.setEnabled(true)
        controller.selectPreset(0)
        controller.setBandLevel(0.toShort(), 300.toShort())
        controller.resetFlat()
        controller.release()
        assertFalse(controller.state.value.isSupported)
    }
}
