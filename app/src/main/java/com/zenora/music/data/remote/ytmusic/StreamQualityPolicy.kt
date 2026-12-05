/*
 * ZENORA — GPL-3.0
 * Per-network streaming ceiling, mirroring the data-saver switch in BitChord.
 */
package com.zenora.music.data.remote.ytmusic

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.zenora.music.data.prefs.AppSettings
import com.zenora.music.data.prefs.AudioQuality
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Maps a listener-facing quality choice to the bitrate the resolver should aim
 * for. The catalogue never exposes a lossless rendition, so "High" simply means
 * "take the best available".
 */
object AudioQualityCeiling {

    const val SAVER_BITRATE = 64_000
    const val BALANCED_BITRATE = 132_000

    fun forQuality(quality: AudioQuality): Int = when (quality) {
        AudioQuality.DATA_SAVER -> SAVER_BITRATE
        AudioQuality.BALANCED -> BALANCED_BITRATE
        AudioQuality.HIGH -> Int.MAX_VALUE
    }

    /**
     * Picks the rendition closest to the ceiling. Anything at or below it is
     * preferred, highest first; when nothing fits, the smallest available stream
     * is used rather than failing playback.
     */
    fun select(candidateBitrates: List<Int>, ceiling: Int): Int? {
        if (candidateBitrates.isEmpty()) return null
        val fitting = candidateBitrates.filter { it <= ceiling }
        return fitting.maxOrNull() ?: candidateBitrates.minOrNull()
    }
}

/**
 * Current ceiling for the active network. Wi-Fi and mobile are configured
 * separately, and the switch is read on every resolve so moving between them
 * takes effect on the next track without restarting playback.
 */
@Singleton
class StreamQualityPolicy @Inject constructor(
    @ApplicationContext private val context: Context
) {

    @Volatile
    var settings: AppSettings = AppSettings()

    fun ceilingBitrate(): Int {
        val quality = if (isUnmetered()) settings.audioQualityWifi else settings.audioQualityMobile
        return AudioQualityCeiling.forQuality(quality)
    }

    private fun isUnmetered(): Boolean {
        val manager = runCatching {
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        }.getOrNull() ?: return true
        val network = manager.activeNetwork ?: return true
        val capabilities = manager.getNetworkCapabilities(network) ?: return true
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
}
