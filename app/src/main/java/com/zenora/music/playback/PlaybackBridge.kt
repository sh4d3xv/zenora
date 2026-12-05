package com.zenora.music.playback

import android.media.audiofx.Equalizer
import android.media.audiofx.Visualizer
import androidx.media3.common.Player
import com.zenora.music.data.audio.AutoEqProfile
import com.zenora.music.data.audio.EqualizerPresets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class EqualizerUiState(
    val available: Boolean = false,
    val enabled: Boolean = false,
    val minLevel: Short = -1500,
    val maxLevel: Short = 1500,
    val levels: List<Short> = emptyList(),
    val centerFrequenciesHz: List<Int> = emptyList(),
    val preset: String? = null
)

/** Technical details of the audio currently decoded, for the stats panel. */
data class PlaybackTechStats(
    val available: Boolean = false,
    val mimeType: String = "",
    val codec: String = "",
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val channelCount: Int = 0,
    val bufferedMs: Long = 0L
)

/**
 * The playback service and the UI run in the same process. This bridge exposes the
 * audio-session effects without crossing a Binder boundary.
 */
object PlaybackBridge {
    /**
     * True while the sleep timer is ramping the player to silence. The
     * crossfade ramp stands down during it so the two do not write different
     * volumes to the same player every few milliseconds.
     */
    @Volatile
    var sleepFadeActive: Boolean = false

    private var equalizer: Equalizer? = null
    private var visualizer: Visualizer? = null
    private var sessionId: Int = 0
    private var autoEqProfile: AutoEqProfile? = null

    private val _equalizerState = MutableStateFlow(EqualizerUiState())
    val equalizerState: StateFlow<EqualizerUiState> = _equalizerState.asStateFlow()

    private val _techStats = MutableStateFlow(PlaybackTechStats())
    val techStats: StateFlow<PlaybackTechStats> = _techStats.asStateFlow()

    fun publishTechStats(stats: PlaybackTechStats) {
        _techStats.value = stats
    }

    private val _waveform = MutableStateFlow(FloatArray(0))
    val waveform: StateFlow<FloatArray> = _waveform.asStateFlow()

    private val _visualizerRunning = MutableStateFlow(false)
    val visualizerRunning: StateFlow<Boolean> = _visualizerRunning.asStateFlow()

    fun onAudioSessionChanged(audioSessionId: Int) {
        if (audioSessionId == sessionId) return
        sessionId = audioSessionId
        releaseEqualizer()
        releaseVisualizer()
        if (audioSessionId != 0) {
            createEqualizer(audioSessionId)
        }
    }

    private fun createEqualizer(audioSessionId: Int) {
        runCatching {
            val eq = Equalizer(0, audioSessionId)
            equalizer = eq
            val range = eq.bandLevelRange
            val levels = (0 until eq.numberOfBands.toInt()).map { band ->
                runCatching { eq.getBandLevel(band.toShort()) }.getOrDefault(0)
            }
            val freqs = (0 until eq.numberOfBands.toInt()).map { band ->
                runCatching { eq.getCenterFreq(band.toShort()) / 1000 }.getOrDefault(0)
            }
            _equalizerState.value = EqualizerUiState(
                available = true,
                enabled = runCatching { eq.enabled }.getOrDefault(false),
                minLevel = range[0],
                maxLevel = range[1],
                levels = levels,
                centerFrequenciesHz = freqs
            )
            autoEqProfile?.let { applyAutoEq(it) }
        }.onFailure {
            _equalizerState.value = EqualizerUiState(available = false)
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        val eq = equalizer ?: return
        runCatching {
            eq.enabled = enabled
            _equalizerState.update { it.copy(enabled = enabled) }
        }
    }

    fun setBandLevel(band: Int, level: Short) {
        val eq = equalizer ?: return
        runCatching {
            eq.setBandLevel(band.toShort(), level)
            _equalizerState.update { state ->
                val updated = state.levels.toMutableList()
                if (band in updated.indices) updated[band] = level
                state.copy(levels = updated, preset = null)
            }
        }
    }

    /**
     * Interpolates a named preset onto this device's actual band layout and
     * applies it, switching the effect on if it was off.
     */
    fun applyPreset(name: String) {
        val eq = equalizer ?: return
        val preset = EqualizerPresets.byName(name) ?: return
        runCatching {
            val range = eq.bandLevelRange
            val bands = eq.numberOfBands.toInt()
            val levels = (0 until bands).map { band ->
                val frequencyHz = eq.getCenterFreq(band.toShort()) / 1000
                EqualizerPresets.levelFor(preset, frequencyHz, range[0], range[1])
            }
            applyLevels(eq, levels, preset.name)
        }
    }

    /**
     * Installs (or clears) the imported AutoEQ profile. When a profile is set it
     * is re-applied to every new audio session, so playback keeps the same
     * tuning after a track change.
     */
    fun setAutoEqProfile(profile: AutoEqProfile?) {
        autoEqProfile = profile
        if (profile != null) applyAutoEq(profile)
    }

    private fun applyAutoEq(profile: AutoEqProfile) {
        val eq = equalizer ?: return
        runCatching {
            val range = eq.bandLevelRange
            val bands = eq.numberOfBands.toInt()
            val levels = (0 until bands).map { band ->
                val frequencyHz = eq.getCenterFreq(band.toShort()) / 1000.0
                val millibels = (profile.gainAt(frequencyHz) * 100.0).toInt()
                millibels.coerceIn(range[0].toInt(), range[1].toInt()).toShort()
            }
            applyLevels(eq, levels, profile.name)
        }
    }

    private fun applyLevels(eq: Equalizer, levels: List<Short>, name: String) {
        levels.forEachIndexed { band, level ->
            eq.setBandLevel(band.toShort(), level)
        }
        eq.enabled = true
        _equalizerState.update {
            it.copy(enabled = true, levels = levels, preset = name)
        }
    }

    fun startVisualizer(): Boolean {
        if (sessionId == 0) return false
        if (visualizer != null) return true
        return runCatching {
            val size = Visualizer.getCaptureSizeRange()[1].coerceAtMost(1024)
            val vis = Visualizer(sessionId)
            vis.captureSize = size
            vis.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(
                        visualizer: Visualizer?,
                        waveform: ByteArray?,
                        samplingRate: Int
                    ) {
                        if (waveform == null) return
                        val step = (waveform.size / 48).coerceAtLeast(1)
                        val points = FloatArray(48) { index ->
                            val sample = waveform[(index * step).coerceAtMost(waveform.lastIndex)]
                            ((sample.toInt() and 0xFF) - 128) / 128f
                        }
                        _waveform.value = points
                    }

                    override fun onFftDataCapture(
                        visualizer: Visualizer?,
                        fft: ByteArray?,
                        samplingRate: Int
                    ) = Unit
                },
                Visualizer.getMaxCaptureRate() / 2,
                true,
                false
            )
            vis.enabled = true
            visualizer = vis
            _visualizerRunning.value = true
            true
        }.getOrDefault(false)
    }

    fun stopVisualizer() {
        releaseVisualizer()
    }

    fun release() {
        releaseEqualizer()
        releaseVisualizer()
    }

    private fun releaseEqualizer() {
        runCatching { equalizer?.enabled = false }
        runCatching { equalizer?.release() }
        equalizer = null
        _equalizerState.value = EqualizerUiState()
    }

    private fun releaseVisualizer() {
        runCatching { visualizer?.enabled = false }
        runCatching { visualizer?.release() }
        visualizer = null
        _visualizerRunning.value = false
        _waveform.value = FloatArray(0)
    }
}
