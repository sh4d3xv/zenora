package com.zenora.music.domain.replay

import com.zenora.music.data.local.entity.ReplayPlayRow
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplayPeriodsTest {

    private fun epoch(text: String): Long = Instant.parse(text).toEpochMilli()

    @Test
    fun thisMonthStartsAtFirstMidnightInTheGivenZone() {
        val now = epoch("2026-12-07T10:30:00Z")
        val range = ReplayPeriods.range(ReplayPeriod.THIS_MONTH, now, ZoneId.of("UTC"))
        assertEquals(epoch("2026-12-01T00:00:00Z"), range.first)
        assertEquals(now, range.last)
    }

    @Test
    fun thisYearStartsOnJanuaryFirst() {
        val now = epoch("2026-12-07T10:30:00Z")
        val range = ReplayPeriods.range(ReplayPeriod.THIS_YEAR, now, ZoneId.of("UTC"))
        assertEquals(epoch("2026-01-01T00:00:00Z"), range.first)
        assertEquals(now, range.last)
    }

    @Test
    fun allTimeCoversEverythingIncludingFutureRows() {
        val range = ReplayPeriods.range(ReplayPeriod.ALL_TIME, epoch("2026-12-07T10:30:00Z"))
        assertEquals(0L, range.first)
        assertEquals(Long.MAX_VALUE, range.last)
    }

    @Test
    fun monthBoundaryFollowsTheZoneNotUtc() {
        // 02:00 UTC on Jan 1 is already 09:00 on Jan 1 in Jakarta, so the month
        // starts at local midnight, which is 17:00 UTC on Dec 31.
        val now = epoch("2026-01-01T02:00:00Z")
        val range = ReplayPeriods.range(
            ReplayPeriod.THIS_MONTH,
            now,
            ZoneId.of("Asia/Jakarta")
        )
        assertEquals(epoch("2025-12-31T17:00:00Z"), range.first)
    }
}

class ReplayAggregatorTest {

    private fun row(
        trackId: String,
        title: String = "Title",
        artist: String = "Artist",
        album: String = "Album",
        genre: String? = "Pop",
        durationMs: Long = 180_000,
        playedAt: Long = 0
    ) = ReplayPlayRow(trackId, title, artist, album, genre, durationMs, playedAt)

    @Test
    fun emptyLogProducesEmptySummary() {
        val summary = ReplayAggregator.summarize(emptyList())
        assertTrue(summary.isEmpty)
        assertEquals(0, summary.plays)
        assertEquals(0L, summary.listeningMs)
        assertTrue(summary.topTracks.isEmpty())
    }

    @Test
    fun countsPlaysTimeTracksAndArtists() {
        val summary = ReplayAggregator.summarize(
            listOf(
                row("a", durationMs = 100_000),
                row("a", durationMs = 100_000),
                row("b", artist = "Other", durationMs = 50_000)
            )
        )
        assertEquals(3, summary.plays)
        assertEquals(250_000L, summary.listeningMs)
        assertEquals(2, summary.uniqueTracks)
        assertEquals(2, summary.uniqueArtists)
        assertFalse(summary.isEmpty)
    }

    @Test
    fun topTracksOrderByPlaysThenTitle() {
        val summary = ReplayAggregator.summarize(
            listOf(
                row("b", title = "Beta"),
                row("a", title = "Alpha"),
                row("c", title = "Gamma"),
                row("c", title = "Gamma")
            )
        )
        assertEquals("Gamma", summary.topTracks.first().title)
        assertEquals(2, summary.topTracks.first().plays)
        // One play each: alphabetical tie-break.
        assertEquals(listOf("Alpha", "Beta"), summary.topTracks.drop(1).map { it.title })
    }

    @Test
    fun limitIsAppliedToEveryChart() {
        val rows = (1..10).map { index ->
            row(
                trackId = "t$index",
                title = "Track $index",
                artist = "Artist $index",
                album = "Album $index",
                genre = "Genre $index"
            )
        }
        val summary = ReplayAggregator.summarize(rows, limit = 3)
        assertEquals(3, summary.topTracks.size)
        assertEquals(3, summary.topArtists.size)
        assertEquals(3, summary.topAlbums.size)
        assertEquals(3, summary.topGenres.size)
    }

    @Test
    fun blankArtistAlbumAndGenreAreIgnored() {
        val summary = ReplayAggregator.summarize(
            listOf(
                row("a", artist = "", album = "", genre = null),
                row("b", artist = "  ", album = " ", genre = "   ")
            )
        )
        assertEquals(0, summary.uniqueArtists)
        assertTrue(summary.topArtists.isEmpty())
        assertTrue(summary.topAlbums.isEmpty())
        assertTrue(summary.topGenres.isEmpty())
        assertEquals(2, summary.plays)
    }

    @Test
    fun negativeDurationsDoNotReduceListeningTime() {
        val summary = ReplayAggregator.summarize(
            listOf(
                row("a", durationMs = -5_000),
                row("b", durationMs = 30_000)
            )
        )
        assertEquals(30_000L, summary.listeningMs)
    }

    @Test
    fun zeroLimitKeepsTotalsButDropsCharts() {
        val summary = ReplayAggregator.summarize(
            listOf(row("a")),
            limit = 0
        )
        assertEquals(1, summary.plays)
        assertTrue(summary.topTracks.isEmpty())
        assertTrue(summary.topArtists.isEmpty())
    }
}

class ReplayShareTextTest {

    @Test
    fun emptySummarySaysThereIsNoHistory() {
        val text = buildReplayShareText(ReplayPeriod.THIS_MONTH, ReplaySummary())
        assertTrue(text.contains("This month"))
        assertTrue(text.contains("No listening history yet"))
    }

    @Test
    fun summaryIncludesMinutesPlaysAndTopArtists() {
        val summary = ReplayAggregator.summarize(
            listOf(
                rowWithArtist("a", "Nova", 120_000),
                rowWithArtist("b", "Nova", 60_000)
            )
        )
        val text = buildReplayShareText(ReplayPeriod.THIS_YEAR, summary)
        assertTrue(text.contains("3 min listened"))
        assertTrue(text.contains("2 plays"))
        assertTrue(text.contains("Nova"))
    }

    private fun rowWithArtist(trackId: String, artist: String, durationMs: Long) =
        ReplayPlayRow(
            trackId = trackId,
            title = "Song $trackId",
            artist = artist,
            album = "Album",
            genre = "Pop",
            durationMs = durationMs,
            playedAt = 0
        )
}
