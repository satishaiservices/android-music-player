package com.satish.musicplayer.data.security

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore

/**
 * Validates URIs and incoming intents so malformed or spoofed external inputs are safely ignored.
 */
object UriSecurity {

    private val ALLOWED_AUTHORITIES = setOf(
        MediaStore.AUTHORITY,
        "media",
    )

    fun isSafeLocalContentUri(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        return try {
            val uri = Uri.parse(uriString.trim())
            isSafeLocalContentUri(uri)
        } catch (_: Throwable) {
            false
        }
    }

    fun isSafeLocalContentUri(uri: Uri?): Boolean {
        if (uri == null) return false
        return try {
            val scheme = uri.scheme?.lowercase()
            val authority = uri.authority?.lowercase()
            scheme == ContentResolver.SCHEME_CONTENT &&
                authority != null &&
                authority in ALLOWED_AUTHORITIES
        } catch (_: Throwable) {
            false
        }
    }

    fun safeParseMediaUri(uriString: String?): Uri? {
        if (!isSafeLocalContentUri(uriString)) return null
        return try {
            Uri.parse(uriString!!.trim())
        } catch (_: Throwable) {
            null
        }
    }

    fun sanitizeIncomingIntent(intent: Intent?): Intent? {
        if (intent == null) return null
        return try {
            val action = intent.action
            if (action == null || action == Intent.ACTION_MAIN) {
                intent
            } else if (action == Intent.ACTION_VIEW) {
                val data = intent.data
                if (isSafeLocalContentUri(data)) intent else null
            } else {
                null
            }
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
