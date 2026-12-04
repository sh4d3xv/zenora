package com.zenora.music.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EqualizerPresetsTest {

    @Test
    fun everyPresetHasAnchorsAndIsUniqueByName() {
        assertTrue(EqualizerPresets.all.size >= 8)
        assertEquals(
            EqualizerPresets.all.size,
            EqualizerPresets.all.map { it.name }.distinct().size
        )
        EqualizerPresets.all.forEach { preset ->
            assertTrue(preset.name, preset.curve.size >= 3)
        }
    }

    @Test
    fun lookupIsCaseInsensitive() {
        assertNotNull(EqualizerPresets.byName("bass boost"))
        assertNull(EqualizerPresets.byName("does-not-exist"))
    }

    @Test
    fun flatPresetProducesSilenceOnAnyBandLayout() {
        val flat = EqualizerPresets.byName("Flat")!!
        listOf(60, 230, 910, 3_600, 14_000).forEach { frequency ->
            assertEquals(0, EqualizerPresets.levelFor(flat, frequency, -1500, 1500).toInt())
        }
    }

    @Test
    fun anchorsAreInterpolatedBetweenBands() {
        val boost = EqualizerPresets.byName("Bass boost")!!
        // 60 Hz -> 6 dB, 230 Hz -> 4 dB; 145 Hz is halfway and should be 5 dB.
        assertEquals(500, EqualizerPresets.levelFor(boost, 145, -1500, 1500).toInt())
    }

    @Test
    fun gainsOutsideTheCurveUseTheNearestEndpoint() {
        val boost = EqualizerPresets.byName("Bass boost")!!
        assertEquals(600, EqualizerPresets.levelFor(boost, 20, -1500, 1500).toInt())
        assertEquals(-200, EqualizerPresets.levelFor(boost, 20_000, -1500, 1500).toInt())
    }

    @Test
    fun levelsAreClampedToTheDeviceRange() {
        val boost = EqualizerPresets.byName("Bass boost")!!
        assertEquals(300, EqualizerPresets.levelFor(boost, 60, -100, 300).toInt())
        assertEquals(-100, EqualizerPresets.levelFor(boost, 14_000, -100, 300).toInt())
    }
}
