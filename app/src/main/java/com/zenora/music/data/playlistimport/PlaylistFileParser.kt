/*
 * ZENORA — GPL-3.0
 * Universal playlist parsing follows the interchange rules used by Metrolist's
 * playlist importers (GPL-3.0) and ZENORA's PlaylistExport. See NOTICE.md.
 */
package com.zenora.music.data.playlistimport

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.zenora.music.data.export.PlaylistExport
import java.net.URI
import java.util.Locale

internal data class ImportedRow(
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long = 0L,
    val location: String? = null,
    val videoId: String? = null
)

/**
 * Pure parsers for every playlist file ZENORA accepts. Kept free of Android and
 * database types so the exact behaviour is unit-tested.
 *
 * Supported shapes, in the order they are tried:
 *
 *  - JSON: a bare array, or an object with `tracks`/`songs`/`items`/`data`.
 *    This covers the exports of Metrolist, RiMusic, InnerTune/OuterTune and
 *    most Spotify/YouTube Music playlist dumps.
 *  - M3U / M3U8 with `#EXTINF` (duration + `Artist - Title`).
 *  - CSV, semicolon-CSV and TSV with a header row, matched by column name.
 *  - Plain text lines: `Artist - Title`, `Title by Artist`, a YouTube URL or a
 *    bare 11-character video id.
 */
internal object PlaylistFileParser {

    private const val MAX_ROWS = 10_000

    private val bareYoutubeId = Regex("[A-Za-z0-9_-]{11}")
    private val youtubeHosts = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtu.be"
    )
    // A separator between two digits is part of titles like 4:44, not a marker.
    private val numbering = Regex("""^\s*(?:\[\d+]|\d+(?![.\-:]\d)[.\-):\s]+)\s*""")

    fun parse(content: String): List<ImportedRow> {
        val text = content.removePrefix("\uFEFF")
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()

        if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            val fromJson = runCatching { parseJson(trimmed) }.getOrNull()
            if (!fromJson.isNullOrEmpty()) return fromJson
        }

        if (trimmed.startsWith("#EXTM3U", ignoreCase = true) ||
            trimmed.contains("#EXTINF:", ignoreCase = true)
        ) {
            val fromM3u = parseM3u(trimmed)
            if (fromM3u.isNotEmpty()) return fromM3u
        }

        for (delimiter in listOf('\t', ';', ',')) {
            if (trimmed.contains(delimiter)) {
                val rows = parseDelimited(trimmed, delimiter)
                if (rows.isNotEmpty()) return rows
            }
        }

        return parseLines(trimmed)
    }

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
                    val split = splitArtistAndTitle(display)
                    pendingArtist = split.first
                    pendingTitle = split.second.ifBlank { null }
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
                        location = location,
                        videoId = extractVideoId(location)
                    )
                    pendingTitle = null
                    pendingArtist = ""
                    pendingDuration = 0L
                }
            }
            if (rows.size > MAX_ROWS) throw PlaylistImportException("This playlist is too large.")
        }
        return rows
    }

    fun parseCsv(content: String): List<ImportedRow> =
        PlaylistExport.parseCsv(content).mapNotNull { row ->
            rowToImported(
                title = row.firstValue("title", "name", "track", "song", "trackname"),
                artist = row.firstValue("artist", "artists", "album_artist", "artistname", "creator"),
                album = row.firstValue("album", "albumname", "release_name"),
                duration = row.firstValue("duration_ms", "duration", "durationms"),
                durationIsMillis = row.containsKey("duration_ms") || row.containsKey("durationms"),
                reference = row.firstValue(
                    "url", "location", "path", "uri", "videoid", "video_id", "youtubeid"
                )
            )
        }

    private fun parseDelimited(content: String, delimiter: Char): List<ImportedRow> {
        val rows = splitDelimited(content, delimiter)
        if (rows.isEmpty()) return emptyList()
        val header = rows.first().map { it.trim().lowercase(Locale.ROOT) }
        val hasHeader = header.any {
            it in setOf(
                "title", "name", "track", "song", "artist", "artists", "album",
                "duration", "duration_ms", "url", "uri", "video_id", "videoid"
            )
        }
        if (hasHeader) {
            return rows.drop(1).mapNotNull { values ->
                if (values.size < header.size) return@mapNotNull null
                val map = header.indices.associate { header[it] to values[it] }
                rowToImported(
                    title = map.firstValue("title", "name", "track", "song", "trackname"),
                    artist = map.firstValue("artist", "artists", "album_artist", "artistname", "creator"),
                    album = map.firstValue("album", "albumname", "release_name"),
                    duration = map.firstValue("duration_ms", "duration", "durationms"),
                    durationIsMillis = map.containsKey("duration_ms") || map.containsKey("durationms"),
                    reference = map.firstValue(
                        "url", "location", "path", "uri", "videoid", "video_id", "youtubeid"
                    )
                )
            }.take(MAX_ROWS)
        }

        // Headerless: two columns read as artist,title; three or more as
        // title,artist,album. That is the shape most "copy the list" exports use.
        return rows.mapNotNull { values ->
            val clean = values.map { it.trim() }
            when {
                clean.size >= 3 && clean[0].isNotBlank() -> ImportedRow(
                    title = clean[0],
                    artist = clean[1],
                    album = clean[2].takeIf { it.isNotBlank() }
                )
                clean.size == 2 && clean.any { it.isNotBlank() } -> ImportedRow(
                    title = clean[1].ifBlank { clean[0] },
                    artist = clean[0]
                )
                clean.size == 1 && clean[0].isNotBlank() -> {
                    val (artist, title) = splitArtistAndTitle(clean[0])
                    ImportedRow(title = title, artist = artist)
                }
                else -> null
            }
        }.take(MAX_ROWS)
    }

    private fun parseLines(content: String): List<ImportedRow> =
        content.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("//") }
            .mapNotNull { line ->
                val cleaned = numbering.replace(line, "").trim()
                if (cleaned.isBlank()) return@mapNotNull null
                val videoId = extractVideoId(cleaned)
                val (artist, title) = splitArtistAndTitle(cleaned)
                if (title.isBlank() && videoId == null) return@mapNotNull null
                ImportedRow(
                    title = title.ifBlank { cleaned },
                    artist = artist,
                    videoId = videoId
                )
            }
            .take(MAX_ROWS)
            .toList()

    // ------------------------------------------------------------------ JSON

    private fun parseJson(text: String): List<ImportedRow>? {
        val root = JsonParser.parseString(text)
        val items: JsonArray = when {
            root.isJsonArray -> root.asJsonArray
            root.isJsonObject -> {
                val obj = root.asJsonObject
                listOf("tracks", "songs", "items", "data", "entries", "playlist")
                    .firstNotNullOfOrNull { key ->
                        obj.get(key)?.takeIf { it.isJsonArray }?.asJsonArray
                    }
            }
            else -> null
        } ?: return null

        val rows = items.mapNotNull { element ->
            element.takeIf { it.isJsonObject }?.asJsonObject?.let(::jsonRow)
        }
        // Lenient JSON also accepts a plain array of titles; those are not rows.
        if (rows.isEmpty() && items.any { it.isJsonPrimitive }) return null
        return rows.take(MAX_ROWS)
    }

    private fun jsonRow(obj: JsonObject): ImportedRow? {
        val title = obj.firstString("title", "name", "trackName", "track_name", "song", "songTitle")
        val artist = obj.firstArtist()
        val album = obj.firstString("album", "albumName", "album_name", "collection", "release_name")
        val rawDuration = obj.firstString(
            "durationMs", "duration_ms", "duration", "trackDuration", "length"
        )
        val durationMs = rawDuration?.toLongOrNull()?.let { value ->
            if (value > 1_000L) value else value * 1_000L
        } ?: 0L
        val reference = obj.firstString(
            "videoId", "video_id", "youtubeId", "youtube_id", "url", "uri", "link", "trackUri"
        )
        return rowToImported(
            title = title,
            artist = artist,
            album = album,
            duration = durationMs.takeIf { it > 0L }?.toString(),
            durationIsMillis = true,
            reference = reference
        )
    }

    private fun JsonObject.firstString(vararg keys: String): String? =
        keys.firstNotNullOfOrNull { key ->
            get(key)?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.takeIf { it.isNotBlank() }
        }

    private fun JsonObject.firstArtist(): String {
        val keys = listOf("artist", "artistName", "artist_name", "artists", "creator", "author")
        return keys.firstNotNullOfOrNull { key ->
            val value = get(key) ?: return@firstNotNullOfOrNull null
            when {
                value.isJsonArray -> value.asJsonArray
                    .mapNotNull { item -> jsonName(item) }
                    .takeIf { it.isNotEmpty() }
                    ?.joinToString(", ")
                value.isJsonPrimitive -> value.asString.trim().takeIf { it.isNotBlank() }
                else -> null
            }
        }.orEmpty()
    }

    private fun jsonName(element: JsonElement): String? = when {
        element.isJsonObject -> element.asJsonObject.firstString("name", "title")
        element.isJsonPrimitive -> element.asString.trim().takeIf { it.isNotBlank() }
        else -> null
    }

    // --------------------------------------------------------------- helpers

    private fun rowToImported(
        title: String?,
        artist: String?,
        album: String?,
        duration: String?,
        durationIsMillis: Boolean,
        reference: String?
    ): ImportedRow? {
        val videoId = reference?.let(::extractVideoId)
        val location = reference?.takeIf { videoId == null && looksLikeReference(it) }
        val cleanTitle = title?.trim().orEmpty()
        if (cleanTitle.isBlank() && videoId == null && location == null) return null
        val durationMs = duration?.toLongOrNull()?.let { value ->
            when {
                durationIsMillis -> value
                value in 1..3_600L -> value * 1_000L
                else -> value
            }
        } ?: 0L
        return ImportedRow(
            title = cleanTitle,
            artist = artist?.trim().orEmpty(),
            album = album?.trim()?.takeIf { it.isNotBlank() },
            durationMs = durationMs,
            location = location,
            videoId = videoId
        )
    }

    private fun looksLikeReference(value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return false
        return trimmed.contains("://") ||
            trimmed.startsWith("content:") ||
            trimmed.startsWith("/") ||
            trimmed.startsWith("./") ||
            trimmed.startsWith("../") ||
            trimmed.contains('/') ||
            trimmed.contains('\\')
    }

    internal fun extractVideoId(input: String): String? {
        val value = input.trim()
        if (value.isEmpty()) return null
        if (value.matches(bareYoutubeId)) return value
        val uri = runCatching { URI(value) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        if (host !in youtubeHosts) return null
        if (host == "youtu.be") {
            return uri.path
                ?.trim('/')
                ?.substringBefore('/')
                ?.takeIf { it.matches(bareYoutubeId) }
        }
        val path = uri.path?.trimEnd('/').orEmpty()
        if (path != "/watch") return null
        return queryParam(uri.rawQuery, "v")?.takeIf { it.matches(bareYoutubeId) }
    }

    private fun queryParam(rawQuery: String?, name: String): String? {
        val query = rawQuery ?: return null
        return query.split('&').firstNotNullOfOrNull { pair ->
            val key = pair.substringBefore('=')
            if (key == name) pair.substringAfter('=', "").takeIf { it.isNotBlank() } else null
        }
    }

    internal fun splitArtistAndTitle(line: String): Pair<String, String> {
        val trimmed = line.trim().trim('"', '\'', '“', '”')
        val byMatch = Regex("""^(.+?)\s+by\s+(.+)$""", RegexOption.IGNORE_CASE).find(trimmed)
        if (byMatch != null) {
            val title = byMatch.groupValues[1].trim()
            val artist = byMatch.groupValues[2].trim()
            if (title.isNotBlank() && artist.isNotBlank()) return artist to title
        }
        for (separator in listOf(" - ", " – ", " — ", " | ", " : ")) {
            val index = trimmed.indexOf(separator)
            if (index > 0 && index + separator.length < trimmed.length) {
                val artist = trimmed.substring(0, index).trim().trim('"', '\'', '“', '”')
                val title = trimmed.substring(index + separator.length).trim().trim('"', '\'', '“', '”')
                if (artist.isNotBlank() && title.isNotBlank()) return artist to title
            }
        }
        return "" to trimmed
    }

    private fun Map<String, String>.firstValue(vararg keys: String): String? =
        keys.firstNotNullOfOrNull { key -> this[key]?.takeIf { it.isNotBlank() } }

    private fun splitDelimited(content: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val field = StringBuilder()
        val row = mutableListOf<String>()
        var quoted = false
        var index = 0
        while (index < content.length) {
            val char = content[index]
            when {
                quoted && char == '"' && content.getOrNull(index + 1) == '"' -> {
                    field.append('"')
                    index++
                }
                char == '"' -> quoted = !quoted
                char == delimiter && !quoted -> {
                    row.add(field.toString())
                    field.setLength(0)
                }
                (char == '\n' || char == '\r') && !quoted -> {
                    if (char == '\r' && content.getOrNull(index + 1) == '\n') index++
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
        return rows
    }
}
