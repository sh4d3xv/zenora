package com.zenora.music.data.export

import com.zenora.music.domain.model.Track

/**
 * Playlist interchange without any server: M3U for players, CSV for
 * spreadsheets. Pure functions, so the exact output is unit-tested.
 */
object PlaylistExport {

    fun toM3u(name: String, tracks: List<Track>): String = buildString {
        appendLine("#EXTM3U")
        appendLine("#PLAYLIST:$name")
        tracks.forEach { track ->
            val seconds = (track.durationMs / 1000L).coerceAtLeast(0L)
            append("#EXTINF:").append(seconds).append(',')
            append(track.artist.ifBlank { "Unknown artist" })
                .append(" - ")
                .append(track.title)
            appendLine()
            appendLine(location(track))
        }
    }

    fun toCsv(tracks: List<Track>): String = buildString {
        appendLine("title,artist,album,duration_ms,source,url")
        tracks.forEach { track ->
            listOf(
                track.title,
                track.artist,
                track.album,
                track.durationMs.toString(),
                track.source.name,
                location(track)
            ).joinToString(",") { escape(it) }.let { appendLine(it) }
        }
    }

    /** Minimal RFC 4180 quoting: wrap when the value has a comma, quote or newline. */
    fun escape(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        if (!needsQuotes) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }

    fun parseCsv(text: String): List<Map<String, String>> {
        val rows = mutableListOf<List<String>>()
        val field = StringBuilder()
        val row = mutableListOf<String>()
        var quoted = false
        var index = 0
        while (index < text.length) {
            val char = text[index]
            when {
                quoted && char == '"' && text.getOrNull(index + 1) == '"' -> {
                    field.append('"')
                    index++
                }
                char == '"' -> quoted = !quoted
                char == ',' && !quoted -> {
                    row.add(field.toString())
                    field.setLength(0)
                }
                (char == '\n' || char == '\r') && !quoted -> {
                    if (char == '\r' && text.getOrNull(index + 1) == '\n') index++
                    row.add(field.toString())
                    field.setLength(0)
                    if (row.any { it.isNotBlank() }) rows.add(row.toList())
                    row.clear()
                }
                else -> field.append(char)
            }
            index++
        }
        row.add(field.toString())
        if (row.any { it.isNotBlank() }) rows.add(row.toList())
        if (rows.isEmpty()) return emptyList()
        val header = rows.first().map { it.trim().lowercase() }
        return rows.drop(1).mapNotNull { values ->
            if (values.size < header.size) null
            else header.indices.associate { header[it] to values[it] }
        }
    }

    private fun location(track: Track): String =
        track.uri?.takeIf { it.isNotBlank() }
            ?: track.externalUrl?.takeIf { it.isNotBlank() }
            ?: ""
}
