package com.satish.musicplayer

import android.app.Application
import android.graphics.Bitmap
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.satish.musicplayer.data.db.MusicDatabase
import com.satish.musicplayer.data.repository.MediaStoreRepository
import com.satish.musicplayer.playback.EqualizerController
import com.satish.musicplayer.playback.PlaybackManager

class MusicPlayerApp : Application(), ImageLoaderFactory {

    val database: MusicDatabase by lazy {
        MusicDatabase.getInstance(this)
    }

    val repository: MediaStoreRepository by lazy {
        MediaStoreRepository(
            context = this,
            songDao = database.songDao(),
        )
    }

    val equalizerController: EqualizerController by lazy {
        EqualizerController()
    }

    val playbackManager: PlaybackManager by lazy {
        PlaybackManager(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .allowHardware(true)
            .crossfade(false)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("album_art_cache"))
                    .maxSizeBytes(32L * 1024L * 1024L)
                    .build()
            }
            .build()
    }
}
