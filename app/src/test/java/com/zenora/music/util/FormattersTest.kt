package com.zenora.music.util

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattersTest {

    @Test
    fun durationUnderOneHourFormatsAsMinutesSeconds() {
        assertEquals("3:07", formatDuration(187_000L))
        assertEquals("0:59", formatDuration(59_000L))
        assertEquals("10:00", formatDuration(600_000L))
    }

    @Test
    fun durationOverOneHourIncludesHours() {
        assertEquals("1:02:03", formatDuration(3_723_000L))
        assertEquals("2:00:00", formatDuration(7_200_000L))
    }

    @Test
    fun durationUnknownIsPlaceholder() {
        assertEquals("--:--", formatDuration(0L))
        assertEquals("--:--", formatDuration(-5L))
    }

    @Test
    fun listeningTimeUsesHoursWhenLongEnough() {
        assertEquals("0m", formatListeningTime(0L))
        assertEquals("45m", formatListeningTime(45 * 60_000L))
        assertEquals("2h 5m", formatListeningTime((2 * 60 + 5) * 60_000L))
    }

    @Test
    fun countsAbbreviateThousands() {
        assertEquals("999", formatCount(999))
        assertEquals("1.5k", formatCount(1500))
        assertEquals("12.0k", formatCount(12_000))
    }
}
