/*
 * ZENORA — GPL-3.0
 * Short fades at a track boundary, driven from the service's own player.
 */
package com.zenora.music.playback

import androidx.media3.common.MediaMetadata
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

    /**
     * True when [next] is the following track of the same album and the
     * numbered sequence is intact. Those joins are meant to be silent, so the
     * crossfade stands down and the demuxer's own gapless join is heard.
     *
     * Albums without a title, compilations that reset numbering, and shuffled
     * queues never qualify — a wrong guess would be audible.
     */
    fun continuesAlbum(previous: MediaMetadata?, next: MediaMetadata?): Boolean =
        continuesAlbum(
            previousAlbum = previous?.albumTitle?.toString(),
            previousTrack = previous?.trackNumber,
            nextAlbum = next?.albumTitle?.toString(),
            nextTrack = next?.trackNumber
        )

    /** Primitive form so the rule is unit-testable without Media3 objects. */
    fun continuesAlbum(
        previousAlbum: String?,
        previousTrack: Int?,
        nextAlbum: String?,
        nextTrack: Int?
    ): Boolean {
        val album = previousAlbum?.trim().orEmpty()
        if (album.isEmpty()) return false
        if (!album.equals(nextAlbum?.trim(), ignoreCase = true)) return false
        val previousNumber = previousTrack ?: return false
        val nextNumber = nextTrack ?: return false
        return nextNumber == previousNumber + 1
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
    private val fadeSeconds: () -> Int,
    private val gaplessEnabled: () -> Boolean = { true }
) : Player.Listener {

    private var job: Job? = null
    private var fadeInPending = false

    /** Metadata of the track that was current before the last transition. */
    private var previousMetadata: MediaMetadata? = null

    fun start() {
        if (job != null) return
        previousMetadata = player.currentMediaItem?.mediaMetadata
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
        previousMetadata = null
        runCatching { player.volume = 1f }
    }

    override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
        val metadata = mediaItem?.mediaMetadata
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
            // A gap-less continuation keeps full volume on both sides of the
            // join; anything else fades in normally.
            val continuation = gaplessEnabled() &&
                FadeAudio.continuesAlbum(previousMetadata, metadata)
            fadeInPending = !continuation
        }
        previousMetadata = metadata
    }

    private fun gaplessJoinAhead(): Boolean {
        if (!gaplessEnabled()) return false
        if (!player.hasNextMediaItem()) return false
        if (player.repeatMode == Player.REPEAT_MODE_ONE) return false
        val index = player.currentMediaItemIndex
        if (index < 0 || index + 1 >= player.mediaItemCount) return false
        return FadeAudio.continuesAlbum(
            player.getMediaItemAt(index).mediaMetadata,
            player.getMediaItemAt(index + 1).mediaMetadata
        )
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
        val hasNext = player.hasNextMediaItem() &&
            player.repeatMode != Player.REPEAT_MODE_ONE &&
            !gaplessJoinAhead()
        val gain = FadeAudio.gain(
            positionMs = position,
            durationMs = duration,
            fadeMs = fadeMs,
            hasNext = hasNext,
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
