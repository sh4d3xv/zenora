package com.zenora.music.domain.history

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryTimeTest {

    private fun epoch(text: String): Long = Instant.parse(text).toEpochMilli()

    private val now = epoch("2026-03-15T18:00:00Z")
    private val utc = ZoneId.of("UTC")

    @Test
    fun todayIncludesTheClockTime() {
        assertEquals(
            "Today, 09:30",
            HistoryTime.label(epoch("2026-03-15T09:30:00Z"), now, utc)
        )
    }

    @Test
    fun yesterdayIsNamedRatherThanDated() {
        assertEquals(
            "Yesterday, 23:05",
            HistoryTime.label(epoch("2026-03-14T23:05:00Z"), now, utc)
        )
    }

    @Test
    fun earlierThisYearOmitsTheYear() {
        assertEquals(
            "3 Mar, 09:30",
            HistoryTime.label(epoch("2026-03-03T09:30:00Z"), now, utc)
        )
    }

    @Test
    fun previousYearsIncludeTheYear() {
        assertEquals(
            "3 Mar 2025, 09:30",
            HistoryTime.label(epoch("2025-03-03T09:30:00Z"), now, utc)
        )
    }

    @Test
    fun todayAndYesterdayFollowTheZoneNotUtc() {
        // 00:30 UTC on Jan 1 is still Dec 31 in Los Angeles.
        val newYear = epoch("2026-01-01T10:00:00Z")
        assertEquals(
            "Yesterday, 16:30",
            HistoryTime.label(
                playedAt = epoch("2026-01-01T00:30:00Z"),
                now = newYear,
                zone = ZoneId.of("America/Los_Angeles")
            )
        )
    }
}
