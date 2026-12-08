/*
 * ZENORA — GPL-3.0
 * Bounded auto-skip: a broken queue must not walk itself to the end.
 *
 * Ported from BitChord/Metrolist's "playback failure auto skip" behaviour:
 * at most N consecutive failures are skipped, and a track that actually
 * played for a healthy stretch re-arms the counter.
 */
package com.zenora.music.playback

class FailureSkipPolicy(
    private val maxConsecutive: Int = 3,
    private val healthyProgressMs: Long = 30_000L
) {

    private var failures = 0

    val consecutiveFailures: Int get() = failures

    /**
     * Records a failure and answers whether the queue may advance.
     *
     * [positionMs] is how far the failing item had played. A track that got
     * past [healthyProgressMs] is treated as a fresh start, so a long album
     * with one bad file at the end does not exhaust the budget.
     */
    fun onError(positionMs: Long): Boolean {
        if (positionMs >= healthyProgressMs) failures = 0
        failures++
        return failures <= maxConsecutive
    }

    /** Called when the user picks a track: their intent resets the budget. */
    fun reset() {
        failures = 0
    }
}
