package com.zenora.music.data.scrobble

import com.zenora.music.domain.model.Track
import kotlin.math.min

/**
 * Last.fm scrobble eligibility, isolated so it can be tested.
 *
 * Last.fm's own rule: a track must be longer than 30 seconds and played for at
 * least half its duration or 4 minutes, whichever comes first.
 */
object ScrobbleRules {

    const val MIN_TRACK_MS = 30_000L
    const val MAX_THRESHOLD_MS = 240_000L

    fun thresholdMs(durationMs: Long): Long =
        if (durationMs <= 0L) MAX_THRESHOLD_MS
        else min(durationMs / 2, MAX_THRESHOLD_MS)

    fun shouldScrobble(positionMs: Long, durationMs: Long): Boolean {
        if (durationMs > 0L && durationMs < MIN_TRACK_MS) return false
        if (positionMs <= 0L) return false
        return positionMs >= thresholdMs(durationMs)
    }

    fun isScrobbable(track: Track): Boolean =
        track.playable && track.title.isNotBlank() && track.artist.isNotBlank()
}
