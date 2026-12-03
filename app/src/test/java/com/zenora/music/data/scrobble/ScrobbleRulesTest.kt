package com.zenora.music.data.scrobble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrobbleRulesTest {

    @Test
    fun thresholdIsHalfTheTrackUpToFourMinutes() {
        assertEquals(60_000L, ScrobbleRules.thresholdMs(120_000L))
        assertEquals(120_000L, ScrobbleRules.thresholdMs(240_000L))
        assertEquals(240_000L, ScrobbleRules.thresholdMs(600_000L))
    }

    @Test
    fun unknownDurationUsesFourMinuteCap() {
        assertEquals(240_000L, ScrobbleRules.thresholdMs(0L))
    }

    @Test
    fun shortTracksAreNeverScrobbled() {
        assertFalse(ScrobbleRules.shouldScrobble(29_000L, 29_000L))
    }

    @Test
    fun scrobblesAfterHalfTheTrack() {
        assertFalse(ScrobbleRules.shouldScrobble(59_999L, 120_000L))
        assertTrue(ScrobbleRules.shouldScrobble(60_000L, 120_000L))
    }

    @Test
    fun longTracksScrobbleAtFourMinutes() {
        assertFalse(ScrobbleRules.shouldScrobble(239_999L, 900_000L))
        assertTrue(ScrobbleRules.shouldScrobble(240_000L, 900_000L))
    }

    @Test
    fun zeroPositionIsNotScrobbled() {
        assertFalse(ScrobbleRules.shouldScrobble(0L, 120_000L))
    }
}
