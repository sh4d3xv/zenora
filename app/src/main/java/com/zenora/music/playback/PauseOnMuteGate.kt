/*
 * ZENORA — GPL-3.0
 * Pause-on-mute policy kept pure so the service and tests share one truth.
 */
package com.zenora.music.playback

enum class VolumeAction { NONE, PAUSE, RESUME }

class PauseOnMuteGate {

    private var wasMuted: Boolean? = null
    private var pausedByMute = false

    /** Seed the observed state without triggering an action. */
    fun reset(muted: Boolean) {
        wasMuted = muted
        pausedByMute = false
    }

    /** The user took over transport, so never auto-resume on unmute. */
    fun cancelResume() {
        pausedByMute = false
    }

    fun onVolumeChanged(muted: Boolean, enabled: Boolean, playing: Boolean): VolumeAction {
        val previous = wasMuted
        wasMuted = muted
        if (!enabled) {
            pausedByMute = false
            return VolumeAction.NONE
        }
        if (previous == null || previous == muted) return VolumeAction.NONE
        if (muted && playing) {
            pausedByMute = true
            return VolumeAction.PAUSE
        }
        if (!muted && pausedByMute) {
            pausedByMute = false
            return VolumeAction.RESUME
        }
        return VolumeAction.NONE
    }
}
