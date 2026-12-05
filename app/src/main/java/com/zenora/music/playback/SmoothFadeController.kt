/*
 * ZENORA — GPL-3.0
 * Short fades at a track boundary, driven from the service's own player.
 */
package com.zenora.music.playback

import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Volume curve for one track that is either arriving or leaving.
 *
 * Kept pure so the shape can be tested without a player: a track fading out
 * follows its remaining time, a track fading in follows its elapsed time, and
 * anything outside a fade window plays at full gain.
 */
object FadeAudio {

    fun gain(
        positionMs: Long,
        durationMs: Long,
        fadeMs: Long,
        hasNext: Boolean,
        fadeIn: Boolean
    ): Float {
        if (fadeMs <= 0L) return 1f
        if (fadeIn && positionMs in 0 until fadeMs) {
            return (positionMs.toFloat() / fadeMs).coerceIn(0f, 1f)
        }
        if (hasNext && durationMs > 0L) {
            val remaining = durationMs - positionMs
            if (remaining in 0..fadeMs) {
                return (remaining.toFloat() / fadeMs).coerceIn(0f, 1f)
            }
        }
        return 1f
    }
}

/**
 * Applies [AppSettings.crossfadeSeconds] as a smooth dip at the join.
 *
 * A true overlap needs two decoders, and ZENORA's session owns a single
 * ExoPlayer so that the queue, the notification, audio focus and Android Auto
 * can never disagree about what is playing. This keeps that one engine and
 * makes the boundary inaudible instead: the outgoing track ramps down over the
 * last N seconds, the incoming one ramps up over the first N seconds, and the
 * gap between them is the demuxer's own gapless join.
 *
 * The sleep timer owns the volume during its own fade, so this controller
 * stands down while one is running.
 */
class SmoothFadeController(
    private val player: Player,
    private val scope: CoroutineScope,
    private val fadeSeconds: () -> Int
) : Player.Listener {

    private var job: Job? = null
    private var fadeInPending = false

    fun start() {
        if (job != null) return
        player.addListener(this)
        job = scope.launch {
            while (isActive) {
                applyGain()
                delay(TICK_MS)
            }
        }
    }

    fun release() {
        job?.cancel()
        job = null
        player.removeListener(this)
        runCatching { player.volume = 1f }
    }

    override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
            fadeInPending = true
        }
    }

    private fun applyGain() {
        if (PlaybackBridge.sleepFadeActive) return
        val seconds = fadeSeconds().coerceIn(0, MAX_FADE_SECONDS)
        if (seconds <= 0) {
            if (player.volume != 1f) runCatching { player.volume = 1f }
            fadeInPending = false
            return
        }
        if (!player.isPlaying) return
        val duration = player.duration
        if (duration <= 0L) return
        val fadeMs = seconds * 1000L
        val position = player.currentPosition.coerceAtLeast(0L)
        if (fadeInPending && position >= fadeMs) fadeInPending = false
        val gain = FadeAudio.gain(
            positionMs = position,
            durationMs = duration,
            fadeMs = fadeMs,
            hasNext = player.hasNextMediaItem() && player.repeatMode != Player.REPEAT_MODE_ONE,
            fadeIn = fadeInPending
        )
        if (kotlin.math.abs(player.volume - gain) > VOLUME_EPSILON) {
            runCatching { player.volume = gain }
        }
    }

    private companion object {
        const val TICK_MS = 100L
        const val MAX_FADE_SECONDS = 12
        const val VOLUME_EPSILON = 0.01f
    }
}
