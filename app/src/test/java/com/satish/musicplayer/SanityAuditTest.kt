package com.satish.musicplayer

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.satish.musicplayer.data.repository.MediaStoreRepository
import com.satish.musicplayer.data.security.UriSecurity
import com.satish.musicplayer.playback.EqualizerController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SanityAuditTest {

    @Test
    fun `manifest omits INTERNET permission, disables backup, and brands app as Raga`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Raga", context.getString(R.string.app_name))
        assertEquals("Satish Yadav on www.satishyadav.in", context.getString(R.string.developer_credit))

        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
        )
        val permissions = packageInfo.requestedPermissions?.toList().orEmpty()
        assertFalse("INTERNET permission must NOT be present", "android.permission.INTERNET" in permissions)

        val allowBackup = (context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0
        assertFalse("allowBackup must be disabled for security hardening", allowBackup)
    }

    @Test
    fun `expanded audio formats accepted and zero-byte or corrupted entries skipped`() {
        val validFormats = listOf(
            "song.mp3" to "audio/mpeg",
            "lossless.flac" to "audio/flac",
            "track.m4a" to "audio/mp4",
            "stream.aac" to "audio/aac",
            "master.wav" to "audio/wav",
            "vorbis.ogg" to "audio/ogg",
            "speech.opus" to "audio/opus",
            "voice.amr" to "audio/amr",
            "clip.3gp" to "audio/3gpp",
        )

        validFormats.forEach { (name, mime) ->
            assertTrue(
                "Expected $name ($mime) to be accepted",
                MediaStoreRepository.isSupportedAudioFile(
                    isMusic = 0, // Even when OEM MediaStore sets IS_MUSIC=0 on non-MP3 files
                    isRingtone = 0,
                    isNotification = 0,
                    isAlarm = 0,
                    mimeType = mime,
                    displayName = name,
                    sizeBytes = 1024L,
                    durationMs = 120_000L,
                ),
            )
        }

        // Reject zero-byte or zero-duration corrupted files
        assertFalse(
            MediaStoreRepository.isSupportedAudioFile(
                isMusic = 1,
                isRingtone = 0,
                isNotification = 0,
                isAlarm = 0,
                mimeType = "audio/mpeg",
                displayName = "empty.mp3",
                sizeBytes = 0L,
                durationMs = 10_000L,
            ),
        )
        assertFalse(
            MediaStoreRepository.isSupportedAudioFile(
                isMusic = 1,
                isRingtone = 0,
                isNotification = 0,
                isAlarm = 0,
                mimeType = "audio/flac",
                displayName = "broken.flac",
                sizeBytes = 2048L,
                durationMs = 0L,
            ),
        )
    }

    @Test
    fun `malformed MediaStore metadata and URIs sanitize safely`() {
        val normalized = MediaStoreRepository.normalizeSongEntity(
            id = 42L,
            contentUri = "https://evil.example.com/payload.mp3",
            rawTitle = "   ",
            rawArtist = "<unknown>",
            rawAlbum = null,
            rawYear = -1999,
            rawDurationMs = -500L,
            albumId = -1L,
            dateModified = -10L,
        )

        assertEquals(42L, normalized.id)
        // Unsafe non-content URI falls back to local MediaStore content URI
        assertEquals("content://media/external/audio/media/42", normalized.contentUri)
        assertEquals("Unknown Track", normalized.title)
        assertEquals("Unknown Artist", normalized.artist)
        assertEquals("Unknown Album", normalized.album)
        assertEquals(0, normalized.year)
        assertEquals(0L, normalized.durationMs)
        assertEquals(0L, normalized.albumId)
        assertEquals(0L, normalized.dateModified)

        assertTrue(UriSecurity.isSafeLocalContentUri("content://media/external/audio/media/99"))
        assertFalse(UriSecurity.isSafeLocalContentUri("http://example.com/test.mp3"))
        assertFalse(UriSecurity.isSafeLocalContentUri("content://com.evil.provider/audio/1"))

        val spoofedIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://evil.example.com"))
        assertNull(UriSecurity.sanitizeIncomingIntent(spoofedIntent))

        val validIntent = Intent(Intent.ACTION_VIEW, Uri.parse("content://media/external/audio/media/9"))
        assertNotNull(UriSecurity.sanitizeIncomingIntent(validIntent))
    }

    @Test
    fun `equalizer controller fails gracefully when audio hardware effect is unavailable`() {
        val controller = EqualizerController()
        controller.attachToAudioSession(0)
        assertFalse(controller.state.value.isSupported)

        controller.attachToAudioSession(12345)
        controller.setEnabled(true)
        controller.selectPreset(0)
        controller.setBandLevel(0.toShort(), 300.toShort())
        controller.resetFlat()
        controller.release()
        assertFalse(controller.state.value.isSupported)
    }
}
