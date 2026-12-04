/*
 * ZENORA — GPL-3.0
 * M3U/CSV parsing follows the interchange rules used by Metrolist's playlist
 * importers (GPL-3.0) and ZENORA's PlaylistExport. See NOTICE.md.
 */
package com.zenora.music.data.playlistimport

import com.zenora.music.data.export.PlaylistExport

internal data class ImportedRow(
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long,
    val location: String?
)

/**
 * Pure parsers for the two playlist files ZENORA accepts. Kept free of Android
 * and database types so the exact behaviour is unit-tested.
 */
internal object PlaylistFileParser {

    fun parse(content: String): List<ImportedRow> =
        if (content.trimStart().startsWith("#EXTM3U")) parseM3u(content) else parseCsv(content)

    fun parseM3u(content: String): List<ImportedRow> {
        val rows = mutableListOf<ImportedRow>()
        var pendingTitle: String? = null
        var pendingArtist: String = ""
        var pendingDuration: Long = 0L

        content.lineSequence().forEach { raw ->
            val line = raw.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val payload = line.substringAfter(':').substringBefore(',')
                    val display = line.substringAfter(',', "").trim()
                    pendingDuration = payload.trim().toLongOrNull()?.times(1_000L) ?: 0L
                    val separator = display.indexOf(" - ")
                    if (separator > 0) {
                        pendingArtist = display.substring(0, separator).trim()
                        pendingTitle = display.substring(separator + 3).trim()
                    } else {
                        pendingArtist = ""
                        pendingTitle = display.ifBlank { null }
                    }
                }
                line.startsWith("#") -> Unit
                else -> {
                    val location = line
                    val title = pendingTitle?.takeIf { it.isNotBlank() }
                        ?: location.substringAfterLast('/').substringBeforeLast('.').trim()
                    rows += ImportedRow(
                        title = title,
                        artist = pendingArtist,
                        album = null,
                        durationMs = pendingDuration,
                        location = location
                    )
                    pendingTitle = null
                    pendingArtist = ""
                    pendingDuration = 0L
                }
            }
        }
        return rows
    }

    fun parseCsv(content: String): List<ImportedRow> =
        PlaylistExport.parseCsv(content).mapNotNull { row ->
            fun value(vararg keys: String): String? =
                keys.firstNotNullOfOrNull { key -> row[key]?.takeIf { it.isNotBlank() } }

            val title = value("title", "name", "track", "song") ?: return@mapNotNull null
            val durationMs = value("duration_ms")?.toLongOrNull()
                ?: value("duration")?.toLongOrNull()?.let { seconds ->
                    if (seconds in 1..3_600L) seconds * 1_000L else seconds
                }
                ?: 0L
            ImportedRow(
                title = title.trim(),
                artist = value("artist", "artists", "album_artist").orEmpty().trim(),
                album = value("album")?.trim(),
                durationMs = durationMs,
                location = value("url", "location", "path", "uri")?.trim()
            )
        }
}
