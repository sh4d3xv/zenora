package com.zenora.music.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoEqProfileTest {

    private val profile = """
        Preamp: -6.0 dB
        Filter 1: ON PK Fc 1000 Hz Gain 6.0 dB Q 1.00
        Filter 2: ON LSC Fc 105 Hz Gain 4.0 dB Q 0.70
        Filter 3: ON HSC Fc 10000 Hz Gain -3.0 dB Q 0.70
        Filter 4: ON BP Fc 500 Hz Gain 2.0 dB Q 1.00
    """.trimIndent()

    @Test
    fun parsesPreampAndSupportedFilters() {
        val parsed = AutoEqProfile.parse(profile, "Test")
        assertEquals("Test", parsed.name)
        assertEquals(-6.0, parsed.preampDb, 0.001)
        assertEquals(4, parsed.filters.size)
        assertEquals(AutoEqFilterType.PEAKING, parsed.filters[0].type)
        assertEquals(1000.0, parsed.filters[0].frequencyHz, 0.001)
        assertEquals(6.0, parsed.filters[0].gainDb, 0.001)
        assertEquals(AutoEqFilterType.LOW_SHELF, parsed.filters[1].type)
        assertEquals(AutoEqFilterType.HIGH_SHELF, parsed.filters[2].type)
        assertEquals(AutoEqFilterType.UNSUPPORTED, parsed.filters[3].type)
    }

    @Test
    fun peakingFilterBoostsItsCentreFrequency() {
        val single = AutoEqProfile.parse(
            "Filter 1: ON PK Fc 1000 Hz Gain 6.0 dB Q 1.00",
            "Peak"
        )
        assertEquals(6.0, single.gainAt(1000.0), 0.2)
        assertTrue(single.gainAt(1000.0) > single.gainAt(100.0))
        assertTrue(single.gainAt(1000.0) > single.gainAt(10_000.0))
    }

    @Test
    fun preampIsIncludedInEveryBand() {
        val flat = AutoEqProfile.parse("Preamp: -6.0 dB", "Flat")
        assertEquals(-6.0, flat.gainAt(1000.0), 0.001)
        assertEquals(-6.0, flat.gainAt(20.0), 0.001)
    }

    @Test
    fun lowShelfLiftsTheBassMoreThanTheTreble() {
        val shelf = AutoEqProfile.parse(
            "Filter 1: ON LSC Fc 105 Hz Gain 5.0 dB Q 0.70",
            "Shelf"
        )
        val bass = shelf.gainAt(40.0)
        val treble = shelf.gainAt(5_000.0)
        assertTrue("bass=$bass treble=$treble", bass > treble + 2.0)
    }

    @Test
    fun unusableProfilesAreRejected() {
        val junk = AutoEqProfile.parse("hello world", "Junk")
        assertFalse(AutoEqProfile.isUsable(junk))
        assertTrue(AutoEqProfile.isUsable(AutoEqProfile.parse(profile, "Test")))
    }

    @Test
    fun malformedNumbersAreIgnoredInsteadOfCrashing() {
        val parsed = AutoEqProfile.parse(
            """
            Preamp: nope
            Filter 1: ON PK Fc nope Hz Gain nope dB Q nope
            Filter 2: ON PK Fc 500 Hz Gain 2.0 dB Q 1.00
            """.trimIndent(),
            "Partial"
        )
        assertEquals(0.0, parsed.preampDb, 0.001)
        assertEquals(1, parsed.filters.size)
        assertEquals(500.0, parsed.filters[0].frequencyHz, 0.001)
    }
}
