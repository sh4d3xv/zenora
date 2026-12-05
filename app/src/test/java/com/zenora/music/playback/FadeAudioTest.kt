package com.zenora.music.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class FadeAudioTest {

    @Test
    fun zeroFadeIsAlwaysFullVolume() {
        assertEquals(1f, FadeAudio.gain(0, 200_000, 0, true, true), 0.0001f)
        assertEquals(1f, FadeAudio.gain(199_000, 200_000, 0, true, false), 0.0001f)
    }

    @Test
    fun fadeOutTracksRemainingTime() {
        val fade = 6_000L
        assertEquals(1f, FadeAudio.gain(150_000, 200_000, fade, true, false), 0.0001f)
        assertEquals(0.5f, FadeAudio.gain(197_000, 200_000, fade, true, false), 0.0001f)
        assertEquals(0f, FadeAudio.gain(200_000, 200_000, fade, true, false), 0.0001f)
    }

    @Test
    fun fadeOutIsSkippedWithoutANextItem() {
        assertEquals(1f, FadeAudio.gain(197_000, 200_000, 6_000, false, false), 0.0001f)
    }

    @Test
    fun fadeInTracksElapsedTime() {
        val fade = 4_000L
        assertEquals(0f, FadeAudio.gain(0, 200_000, fade, true, true), 0.0001f)
        assertEquals(0.5f, FadeAudio.gain(2_000, 200_000, fade, true, true), 0.0001f)
        assertEquals(1f, FadeAudio.gain(10_000, 200_000, fade, true, true), 0.0001f)
    }

    @Test
    fun fadeInIsIgnoredWhenNotPending() {
        assertEquals(1f, FadeAudio.gain(1_000, 200_000, 4_000, true, false), 0.0001f)
    }

    @Test
    fun gainNeverExceedsUnitRange() {
        val value = FadeAudio.gain(-500, 200_000, 4_000, true, true)
        assertEquals(true, value in 0f..1f)
    }
}
