package com.zenora.music.domain.history

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Human-readable "when" for a history row. Pure so the Today/Yesterday and
 * year boundaries can be tested without a device clock.
 */
object HistoryTime {
    private val timeOnly = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    private val sameYear = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH)
    private val otherYear = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH)

    fun label(
        playedAt: Long,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): String {
        val played = Instant.ofEpochMilli(playedAt).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val date = played.toLocalDate()
        return when {
            date == today -> "Today, ${played.format(timeOnly)}"
            date == today.minusDays(1) -> "Yesterday, ${played.format(timeOnly)}"
            date.year == today.year -> played.format(sameYear)
            else -> played.format(otherYear)
        }
    }
}
