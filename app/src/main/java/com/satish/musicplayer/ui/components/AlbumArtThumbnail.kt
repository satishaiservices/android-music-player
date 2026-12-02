package com.satish.musicplayer.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

/**
 * Memory-safe album art loader strictly bounded to [maxDecodeSizePx] (128x128 px for list rows)
 * so fast scrolling through 7,000+ tracks never triggers OutOfMemoryError on older devices.
 */
@Composable
fun AlbumArtThumbnail(
    artworkUri: Uri?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    cornerRadius: Dp = 10.dp,
    maxDecodeSizePx: Int = 128,
) {
    val context = LocalContext.current
    var showFallback by remember(artworkUri) { mutableStateOf(artworkUri == null) }

    val imageRequest = remember(artworkUri, maxDecodeSizePx) {
        ImageRequest.Builder(context)
            .data(artworkUri)
            .size(maxDecodeSizePx, maxDecodeSizePx)
            .crossfade(false)
            .allowHardware(true)
            .build()
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (artworkUri != null && !showFallback) {
            AsyncImage(
                model = imageRequest,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onError = { showFallback = true },
            )
        }
        if (showFallback || artworkUri == null) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size * 0.48f),
            )
        }
    }
}
