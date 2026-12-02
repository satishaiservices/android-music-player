package com.satish.musicplayer

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.satish.musicplayer.data.security.UriSecurity
import com.satish.musicplayer.ui.MusicPlayerViewModel
import com.satish.musicplayer.ui.screens.AboutRagaDialog
import com.satish.musicplayer.ui.screens.EqualizerSheet
import com.satish.musicplayer.ui.screens.LibraryScreen
import com.satish.musicplayer.ui.screens.NowPlayingSheet
import com.satish.musicplayer.ui.screens.QueueSheet
import com.satish.musicplayer.ui.theme.RagaTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MusicPlayerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UriSecurity.sanitizeIncomingIntent(intent)
        enableEdgeToEdge()

        setContent {
            RagaTheme {
                RagaPlayerRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(UriSecurity.sanitizeIncomingIntent(intent))
    }
}

@Composable
private fun RagaPlayerRoot(viewModel: MusicPlayerViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasAudioPermission by rememberSaveable { mutableStateOf(checkAudioPermission(context)) }
    var permissionRequestedOnce by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        hasAudioPermission = checkAudioPermission(context)
        if (hasAudioPermission) {
            viewModel.onAudioPermissionGranted()
        }
    }

    // Re-check permission whenever returning from system Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = checkAudioPermission(context)
                hasAudioPermission = granted
                if (granted) {
                    viewModel.onAudioPermissionGranted()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        if (hasAudioPermission) {
            viewModel.onAudioPermissionGranted()
        } else if (!permissionRequestedOnce) {
            permissionRequestedOnce = true
            permissionLauncher.launch(requiredPermissions())
        }
    }

    var showNowPlaying by rememberSaveable { mutableStateOf(false) }
    var showEqualizer by rememberSaveable { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }

    if (!hasAudioPermission) {
        PermissionScreen(
            onRequestPermission = {
                permissionLauncher.launch(requiredPermissions())
            },
            onOpenSettings = {
                try {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    )
                    context.startActivity(intent)
                } catch (_: Throwable) {
                }
            },
        )
        return
    }

    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val totalSongCount by viewModel.totalSongCount.collectAsStateWithLifecycle()
    val favoriteCount by viewModel.favoriteCount.collectAsStateWithLifecycle()
    val favoritesOnly by viewModel.favoritesOnly.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val isCurrentFavorite by viewModel.isCurrentFavorite.collectAsStateWithLifecycle()
    val queuePreview by viewModel.queuePreview.collectAsStateWithLifecycle()
    val equalizerState by viewModel.equalizerState.collectAsStateWithLifecycle()

    LibraryScreen(
        songs = songs,
        totalSongCount = totalSongCount,
        favoriteCount = favoriteCount,
        favoritesOnly = favoritesOnly,
        searchQuery = searchQuery,
        sortOption = sortOption,
        syncState = syncState,
        playbackState = playbackState,
        isCurrentFavorite = isCurrentFavorite,
        onSearchQueryChange = viewModel::updateSearchQuery,
        onSortOptionChange = viewModel::updateSortOption,
        onFavoritesFilterChange = viewModel::setFavoritesOnly,
        onToggleSongFavorite = viewModel::toggleSongFavorite,
        onToggleCurrentFavorite = viewModel::toggleCurrentFavorite,
        onRescanClick = viewModel::rescanLibrary,
        onPlaySongAtIndex = viewModel::playSongFromLibrary,
        onPlayAll = viewModel::playAllFromStart,
        onOpenNowPlaying = { showNowPlaying = true },
        onOpenEqualizer = { showEqualizer = true },
        onOpenAbout = { showAbout = true },
        onTogglePlayPause = viewModel::togglePlayPause,
        onPrevious = viewModel::seekToPrevious,
        onRewindStep = viewModel::rewindStep,
        onNext = viewModel::seekToNext,
        onFastForwardStep = viewModel::fastForwardStep,
    )

    if (showNowPlaying) {
        NowPlayingSheet(
            playbackState = playbackState,
            isFavorite = isCurrentFavorite,
            onDismiss = { showNowPlaying = false },
            onToggleFavorite = viewModel::toggleCurrentFavorite,
            onTogglePlayPause = viewModel::togglePlayPause,
            onPrevious = viewModel::seekToPrevious,
            onRewindStep = viewModel::rewindStep,
            onNext = viewModel::seekToNext,
            onFastForwardStep = viewModel::fastForwardStep,
            onGoToFirst = viewModel::seekToFirst,
            onGoToLast = viewModel::seekToLast,
            onSeekTo = viewModel::seekToPosition,
            onToggleShuffle = viewModel::toggleShuffle,
            onCycleRepeat = viewModel::cycleRepeatMode,
            onOpenQueue = { showQueue = true },
            onOpenEqualizer = { showEqualizer = true },
        )
    }

    if (showEqualizer) {
        EqualizerSheet(
            equalizerState = equalizerState,
            onDismiss = { showEqualizer = false },
            onToggleEnabled = viewModel::setEqualizerEnabled,
            onSelectPreset = viewModel::selectEqualizerPreset,
            onSetBandLevel = viewModel::setEqualizerBandLevel,
            onResetFlat = viewModel::resetEqualizerFlat,
        )
    }

    if (showQueue) {
        QueueSheet(
            currentIndex = playbackState.currentIndex,
            totalQueueSize = playbackState.queueSize,
            queuePreview = queuePreview,
            onDismiss = { showQueue = false },
            onSelectIndex = viewModel::seekToQueueIndex,
            onRemoveIndex = viewModel::removeFromQueueAt,
        )
    }

    if (showAbout) {
        AboutRagaDialog(
            onDismiss = { showAbout = false },
        )
    }
}

@Composable
private fun PermissionScreen(
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.LibraryMusic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(72.dp),
            )
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "Local Audio Access Required",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Raga needs permission to read your device's local audio library and display playback notifications.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onRequestPermission) {
                Text("Grant Permission")
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(onClick = onOpenSettings) {
                Text("Open App Settings")
            }
        }
    }
}

private fun requiredPermissions(): Array<String> {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.POST_NOTIFICATIONS,
        )
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

private fun checkAudioPermission(context: Context): Boolean {
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
