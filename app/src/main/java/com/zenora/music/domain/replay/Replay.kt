package com.zenora.music.domain.replay

import com.zenora.music.data.local.entity.ReplayPlayRow
import com.zenora.music.domain.model.TopArtist
import com.zenora.music.domain.model.TopTrack
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** The stretch of listening a Replay screen is showing. */
enum class ReplayPeriod(val label: String) {
    THIS_MONTH("This month"),
    THIS_YEAR("This year"),
    ALL_TIME("All time")
}

/**
 * Turns a period plus the current clock into the half-open-ish epoch window used
 * by [com.zenora.music.data.local.dao.HistoryDao.observeReplayRows].
 *
 * Kept pure so the month/year boundaries can be tested without a device clock.
 * The range is inclusive on both ends; `ALL_TIME` deliberately uses
 * [Long.MAX_VALUE] so rows written after the screen opened still appear.
 */
object ReplayPeriods {
    fun range(
        period: ReplayPeriod,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): LongRange {
        val zoned = Instant.ofEpochMilli(now).atZone(zone)
        val start = when (period) {
            ReplayPeriod.ALL_TIME -> 0L
            ReplayPeriod.THIS_YEAR -> zoned
                .withDayOfYear(1)
                .truncatedTo(ChronoUnit.DAYS)
                .toInstant()
                .toEpochMilli()
            ReplayPeriod.THIS_MONTH -> zoned
                .withDayOfMonth(1)
                .truncatedTo(ChronoUnit.DAYS)
                .toInstant()
                .toEpochMilli()
        }
        val end = if (period == ReplayPeriod.ALL_TIME) Long.MAX_VALUE else now
        return start..end
    }
}

data class ReplayAlbum(
    val album: String,
    val artist: String,
    val plays: Int
)

data class ReplayGenre(
    val genre: String,
    val plays: Int
)

data class ReplaySummary(
    val plays: Int = 0,
    val listeningMs: Long = 0,
    val uniqueTracks: Int = 0,
    val uniqueArtists: Int = 0,
    val topTracks: List<TopTrack> = emptyList(),
    val topArtists: List<TopArtist> = emptyList(),
    val topAlbums: List<ReplayAlbum> = emptyList(),
    val topGenres: List<ReplayGenre> = emptyList()
) {
    val isEmpty: Boolean get() = plays == 0
}

/**
 * Pure fold over joined history rows. Ties are broken by name/id so the same
 * log always produces the same order, which keeps the UI and tests stable.
 */
object ReplayAggregator {
    fun summarize(rows: List<ReplayPlayRow>, limit: Int = 5): ReplaySummary {
        if (rows.isEmpty()) return ReplaySummary()
        val safeLimit = limit.coerceAtLeast(0)

        val byTrack = rows.groupBy { it.trackId }
        val byArtist = rows
            .filter { it.artist.isNotBlank() }
            .groupBy { it.artist }

        val topTracks = byTrack.values
            .map { group ->
                val first = group.first()
                TopTrack(
                    trackId = first.trackId,
                    title = first.title,
                    artist = first.artist,
                    plays = group.size
                )
            }
            .sortedWith(
                compareByDescending<TopTrack> { it.plays }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.trackId }
            )
            .take(safeLimit)

        val topArtists = byArtist.map { (artist, group) -> TopArtist(artist, group.size) }
            .sortedWith(
                compareByDescending<TopArtist> { it.plays }
                    .thenBy { it.artist.lowercase() }
            )
            .take(safeLimit)

        val topAlbums = rows
            .filter { it.album.isNotBlank() }
            .groupBy { it.album to it.artist }
            .map { (key, group) -> ReplayAlbum(key.first, key.second, group.size) }
            .sortedWith(
                compareByDescending<ReplayAlbum> { it.plays }
                    .thenBy { it.album.lowercase() }
                    .thenBy { it.artist.lowercase() }
            )
            .take(safeLimit)

        val topGenres = rows
            .mapNotNull { row -> row.genre?.trim()?.takeIf { it.isNotEmpty() } }
            .groupingBy { it }
            .eachCount()
            .map { (genre, count) -> ReplayGenre(genre, count) }
            .sortedWith(
                compareByDescending<ReplayGenre> { it.plays }
                    .thenBy { it.genre.lowercase() }
            )
            .take(safeLimit)

        return ReplaySummary(
            plays = rows.size,
            listeningMs = rows.sumOf { it.durationMs.coerceAtLeast(0) },
            uniqueTracks = byTrack.size,
            uniqueArtists = byArtist.size,
            topTracks = topTracks,
            topArtists = topArtists,
            topAlbums = topAlbums,
            topGenres = topGenres
        )
    }
}

/**
 * Plain-text summary for the share sheet. No artwork or personal identifiers are
 * included, so the text is safe to paste anywhere.
 */
fun buildReplayShareText(period: ReplayPeriod, summary: ReplaySummary): String {
    if (summary.isEmpty) {
        return "ZENORA Replay · ${period.label}\nNo listening history yet."
    }
    val minutes = summary.listeningMs / 60_000
    return buildString {
        appendLine("ZENORA Replay · ${period.label}")
        appendLine("$minutes min listened · ${summary.plays} plays")
        appendLine("${summary.uniqueArtists} artists · ${summary.uniqueTracks} tracks")
        if (summary.topArtists.isNotEmpty()) {
            appendLine()
            appendLine("Top artists")
            summary.topArtists.forEachIndexed { index, artist ->
                appendLine("${index + 1}. ${artist.artist} — ${artist.plays} plays")
            }
        }
        if (summary.topTracks.isNotEmpty()) {
            appendLine()
            appendLine("Top tracks")
            summary.topTracks.forEachIndexed { index, track ->
                appendLine("${index + 1}. ${track.title} — ${track.artist}")
            }
        }
        appendLine()
        append("ZENORA · music without limits")
    }
}
