package com.zenora.music.data.remote.ytmusic

import com.zenora.music.data.prefs.AudioQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioQualityCeilingTest {

    @Test
    fun qualityMapsToExpectedCeilings() {
        assertEquals(64_000, AudioQualityCeiling.forQuality(AudioQuality.DATA_SAVER))
        assertEquals(132_000, AudioQualityCeiling.forQuality(AudioQuality.BALANCED))
        assertEquals(Int.MAX_VALUE, AudioQualityCeiling.forQuality(AudioQuality.HIGH))
    }

    @Test
    fun selectsHighestRenditionAtOrBelowCeiling() {
        val streams = listOf(48_000, 64_000, 96_000, 132_000, 160_000)
        assertEquals(64_000, AudioQualityCeiling.select(streams, 64_000))
        assertEquals(132_000, AudioQualityCeiling.select(streams, 140_000))
        assertEquals(160_000, AudioQualityCeiling.select(streams, Int.MAX_VALUE))
    }

    @Test
    fun fallsBackToSmallestWhenNothingFits() {
        assertEquals(200_000, AudioQualityCeiling.select(listOf(200_000, 300_000), 64_000))
    }

    @Test
    fun emptyCandidatesReturnNull() {
        assertNull(AudioQualityCeiling.select(emptyList(), 132_000))
    }
}
