package com.satish.musicplayer.playback

import android.media.audiofx.Equalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class EqualizerBandUi(
    val index: Short,
    val centerFreqHz: Int,
    val label: String,
    val levelMb: Short,
)

data class EqualizerUiState(
    val isSupported: Boolean = false,
    val isEnabled: Boolean = false,
    val audioSessionId: Int = 0,
    val minLevelMb: Short = -1500,
    val maxLevelMb: Short = 1500,
    val bands: List<EqualizerBandUi> = emptyList(),
    val presets: List<String> = emptyList(),
    val selectedPresetIndex: Int? = null,
    val statusMessage: String? = null,
)

/**
 * Safely manages [android.media.audiofx.Equalizer] attached to ExoPlayer's audioSessionId.
 * All AudioEffect calls are wrapped in try/catch so unsupported hardware bands or OEM audio HAL
 * quirks on older devices fail gracefully without crashing.
 */
class EqualizerController {

    private var equalizer: Equalizer? = null
    private var currentSessionId: Int = 0
    private var desiredEnabled: Boolean = false
    private var desiredPresetIndex: Int? = null
    private val desiredBandLevels = mutableMapOf<Short, Short>()

    private val _state = MutableStateFlow(EqualizerUiState())
    val state: StateFlow<EqualizerUiState> = _state.asStateFlow()

    @Synchronized
    fun attachToAudioSession(audioSessionId: Int) {
        if (audioSessionId == 0) return
        if (audioSessionId == currentSessionId && equalizer != null) return

        releaseInternal()
        currentSessionId = audioSessionId

        val fx = try {
            Equalizer(0, audioSessionId)
        } catch (t: Throwable) {
            _state.value = EqualizerUiState(
                isSupported = false,
                isEnabled = false,
                audioSessionId = audioSessionId,
                statusMessage = "Hardware equalizer unavailable on this device",
            )
            return
        }

        equalizer = fx
        try {
            fx.enabled = desiredEnabled

            // Re-apply user's chosen preset or manual band levels if reattaching
            val presetToApply = desiredPresetIndex
            if (presetToApply != null && presetToApply >= 0) {
                try {
                    fx.usePreset(presetToApply.toShort())
                } catch (_: Throwable) {
                    desiredPresetIndex = null
                }
            } else if (desiredBandLevels.isNotEmpty()) {
                desiredBandLevels.forEach { (bandIdx, level) ->
                    try {
                        fx.setBandLevel(bandIdx, level)
                    } catch (_: Throwable) {
                    }
                }
            }

            refreshStateLocked(fx, audioSessionId)
        } catch (t: Throwable) {
            releaseInternal()
            _state.value = EqualizerUiState(
                isSupported = false,
                isEnabled = false,
                audioSessionId = audioSessionId,
                statusMessage = "Unable to initialize equalizer bands",
            )
        }
    }

    @Synchronized
    fun setEnabled(enabled: Boolean) {
        desiredEnabled = enabled
        val fx = equalizer
        if (fx == null) {
            _state.value = _state.value.copy(isEnabled = enabled)
            return
        }
        try {
            fx.enabled = enabled
            refreshStateLocked(fx, currentSessionId)
        } catch (_: Throwable) {
            _state.value = _state.value.copy(
                isEnabled = false,
                statusMessage = "Could not toggle hardware equalizer",
            )
        }
    }

    @Synchronized
    fun selectPreset(presetIndex: Int) {
        desiredPresetIndex = presetIndex
        desiredBandLevels.clear()
        val fx = equalizer ?: return
        try {
            fx.usePreset(presetIndex.toShort())
            refreshStateLocked(fx, currentSessionId)
        } catch (_: Throwable) {
            _state.value = _state.value.copy(
                statusMessage = "Preset could not be applied on this device",
            )
        }
    }

    @Synchronized
    fun setBandLevel(bandIndex: Short, levelMb: Short) {
        desiredPresetIndex = null
        val fx = equalizer ?: return
        try {
            val range = safeBandRange(fx)
            val clamped = levelMb.coerceIn(range.first, range.second)
            desiredBandLevels[bandIndex] = clamped
            fx.setBandLevel(bandIndex, clamped)
            refreshStateLocked(fx, currentSessionId, forceCustomPreset = true)
        } catch (_: Throwable) {
            _state.value = _state.value.copy(
                statusMessage = "Band $bandIndex adjustment unsupported on this hardware",
            )
        }
    }

    @Synchronized
    fun resetFlat() {
        desiredPresetIndex = null
        desiredBandLevels.clear()
        val fx = equalizer ?: return
        try {
            val count = minOf(fx.numberOfBands.toInt(), MAX_UI_BANDS)
            for (i in 0 until count) {
                try {
                    fx.setBandLevel(i.toShort(), 0.toShort())
                } catch (_: Throwable) {
                }
            }
            refreshStateLocked(fx, currentSessionId, forceCustomPreset = true)
        } catch (_: Throwable) {
            _state.value = _state.value.copy(statusMessage = "Could not reset equalizer bands")
        }
    }

    @Synchronized
    fun release() {
        releaseInternal()
        currentSessionId = 0
        _state.value = EqualizerUiState()
    }

    private fun releaseInternal() {
        try {
            equalizer?.release()
        } catch (_: Throwable) {
        } finally {
            equalizer = null
        }
    }

    private fun refreshStateLocked(
        fx: Equalizer,
        sessionId: Int,
        forceCustomPreset: Boolean = false,
    ) {
        val (minMb, maxMb) = safeBandRange(fx)
        val bandCount = try {
            minOf(fx.numberOfBands.toInt(), MAX_UI_BANDS)
        } catch (_: Throwable) {
            0
        }

        val bands = buildList {
            for (i in 0 until bandCount) {
                val band = i.toShort()
                val freqHz = try {
                    fx.getCenterFreq(band) / 1000
                } catch (_: Throwable) {
                    DEFAULT_FREQS_HZ.getOrElse(i) { 1000 }
                }
                val levelMb = try {
                    fx.getBandLevel(band)
                } catch (_: Throwable) {
                    desiredBandLevels[band] ?: 0
                }
                add(
                    EqualizerBandUi(
                        index = band,
                        centerFreqHz = freqHz,
                        label = formatFreqLabel(freqHz),
                        levelMb = levelMb.coerceIn(minMb, maxMb),
                    )
                )
            }
        }

        val presets = try {
            val presetCount = fx.numberOfPresets.toInt().coerceAtLeast(0)
            (0 until presetCount).map { idx ->
                try {
                    fx.getPresetName(idx.toShort()).ifBlank { "Preset ${idx + 1}" }
                } catch (_: Throwable) {
                    "Preset ${idx + 1}"
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }

        val activePreset = if (forceCustomPreset) {
            null
        } else {
            try {
                val current = fx.currentPreset.toInt()
                if (current in presets.indices) current else null
            } catch (_: Throwable) {
                desiredPresetIndex
            }
        }

        val enabled = try {
            fx.enabled
        } catch (_: Throwable) {
            desiredEnabled
        }

        _state.value = EqualizerUiState(
            isSupported = bands.isNotEmpty(),
            isEnabled = enabled,
            audioSessionId = sessionId,
            minLevelMb = minMb,
            maxLevelMb = maxMb,
            bands = bands,
            presets = presets,
            selectedPresetIndex = activePreset,
            statusMessage = null,
        )
    }

    private fun safeBandRange(fx: Equalizer): Pair<Short, Short> {
        return try {
            val range = fx.bandLevelRange
            if (range.size >= 2 && range[0] < range[1]) {
                range[0] to range[1]
            } else {
                (-1500).toShort() to 1500.toShort()
            }
        } catch (_: Throwable) {
            (-1500).toShort() to 1500.toShort()
        }
    }

    private fun formatFreqLabel(freqHz: Int): String {
        return if (freqHz >= 1000) {
            val khz = freqHz / 1000.0
            if (khz % 1.0 == 0.0) {
                "${khz.toInt()} kHz"
            } else {
                String.format(Locale.US, "%.1f kHz", khz)
            }
        } else {
            "$freqHz Hz"
        }
    }

    companion object {
        private const val MAX_UI_BANDS = 5
        private val DEFAULT_FREQS_HZ = listOf(60, 230, 910, 3600, 14000)
    }
}
