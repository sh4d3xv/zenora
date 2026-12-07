package com.zenora.music.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class PauseOnMuteGateTest {

    @Test
    fun firstObservationOnlySeedsTheState() {
        val gate = PauseOnMuteGate()
        assertEquals(VolumeAction.NONE, gate.onVolumeChanged(true, true, true))
    }

    @Test
    fun mutesWhilePlayingPausesOnce() {
        val gate = PauseOnMuteGate()
        gate.reset(false)
        assertEquals(VolumeAction.PAUSE, gate.onVolumeChanged(true, true, true))
        assertEquals(VolumeAction.NONE, gate.onVolumeChanged(true, true, true))
    }

    @Test
    fun unmuteResumesOnlyAfterAutoPause() {
        val gate = PauseOnMuteGate()
        gate.reset(false)
        assertEquals(VolumeAction.PAUSE, gate.onVolumeChanged(true, true, true))
        assertEquals(VolumeAction.RESUME, gate.onVolumeChanged(false, true, false))
        assertEquals(VolumeAction.NONE, gate.onVolumeChanged(false, true, true))
    }

    @Test
    fun manualPlaybackCancelsAutoResume() {
        val gate = PauseOnMuteGate()
        gate.reset(false)
        assertEquals(VolumeAction.PAUSE, gate.onVolumeChanged(true, true, true))
        gate.cancelResume()
        assertEquals(VolumeAction.NONE, gate.onVolumeChanged(false, true, false))
    }

    @Test
    fun mutedWhileAlreadyPausedDoesNotPauseAgain() {
        val gate = PauseOnMuteGate()
        gate.reset(false)
        assertEquals(VolumeAction.NONE, gate.onVolumeChanged(true, true, false))
        assertEquals(VolumeAction.NONE, gate.onVolumeChanged(false, true, false))
    }

    @Test
    fun disabledSettingNeverActs() {
        val gate = PauseOnMuteGate()
        gate.reset(false)
        assertEquals(VolumeAction.NONE, gate.onVolumeChanged(true, false, true))
        assertEquals(VolumeAction.NONE, gate.onVolumeChanged(false, false, false))
    }
}
