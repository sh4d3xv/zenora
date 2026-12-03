package com.zenora.music.data.remote.ytmusic

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject

/**
 * Pure JSON -> model translation for the YouTube Music web/internal responses.
 *
 * Everything here is side-effect free so the parsers can be unit tested with
 * captured fixtures and so upstream layout tweaks stay contained in one file.
 */
object YtMusicParser {

    // ---------------------------------------------------------------- search

    fun parseSearch(root: JsonObject): YtSearchPage {
        val top = root.findAll("musicCardShelfRenderer")
            .firstOrNull()
            ?.let { parseItem(it) }

        val items = mutableListOf<YtItem>()
        root.findAll("musicResponsiveListItemRenderer").forEach { items += parseItem(it) }
        root.findAll("musicTwoRowItemRenderer").forEach { items += parseItem(it) }

        val unique = items
            .filter { it.title.isNotBlank() }
            .distinctBy { it.type to it.stableId }

        val grouped = listOf(
            "Songs" to unique.filter { it.type == YtItemType.SONG || it.type == YtItemType.VIDEO },
            "Albums" to unique.filter { it.type == YtItemType.ALBUM },
            "Artists" to unique.filter { it.type == YtItemType.ARTIST },
            "Playlists" to unique.filter { it.type == YtItemType.PLAYLIST },
            "Other" to unique.filter {
                it.type == YtItemType.UNKNOWN || it.type == YtItemType.EPISODE
            }
        ).mapNotNull { (name, list) -> if (list.isEmpty()) null else YtSection(name, list) }

        return YtSearchPage(topResult = top, sections = grouped)
    }

    // ---------------------------------------------------------------- browse

    fun parseBrowse(root: JsonObject): YtBrowsePage {
        val header = parseHeader(root)

        val tracks = root.findAll("musicResponsiveListItemRenderer")
            .map { parseItem(it) }
            .filter { it.title.isNotBlank() && (it.videoId != null || it.browseId != null) }
            .distinctBy { it.stableId }

        val sections = mutableListOf<YtSection>()
        root.findAll("musicCarouselShelfRenderer").forEach { shelf ->
            val title = shelf.obj("header")
                ?.findFirstObject("musicCarouselShelfBasicHeaderRenderer")
                ?.obj("title")
                ?.text()
            val items = shelf.arr("contents")?.mapNotNull { content ->
                val o = content.asJsonObject
                o.findFirstObject("musicTwoRowItemRenderer")
                    ?: o.findFirstObject("musicResponsiveListItemRenderer")
            }.orEmpty().map { parseItem(it) }
                .filter { it.title.isNotBlank() }
                .distinctBy { it.stableId }
            if (items.isNotEmpty()) sections += YtSection(title, items)
        }

        return YtBrowsePage(header = header, tracks = tracks, sections = sections)
    }

    fun parseHeader(root: JsonObject): YtHeader? {
        val header = root.findFirstObject("musicResponsiveHeaderRenderer")
            ?: root.findFirstObject("musicDetailHeaderRenderer")
            ?: root.findFirstObject("musicImmersiveHeaderRenderer")
            ?: return null

        val title = header.obj("title")?.text()
            ?: header.obj("straplineTextOne")?.text()
            ?: return null

        val subtitle = header.obj("subtitle")?.text()
            ?: header.arr("subtitle")?.joinToString(", ") { it.asString }
            ?: header.obj("straplineTextOne")?.text().orEmpty()

        val description = header.obj("description")?.text()
            ?: header.findFirstObject("musicDescriptionShelfRenderer")?.obj("description")?.text()
            ?: ""

        val thumbnail = header.obj("thumbnail")
            ?.findFirstObject("musicThumbnailRenderer")
            ?.thumbnailUrl()

        return YtHeader(
            title = title,
            subtitle = subtitle,
            description = description,
            thumbnail = thumbnail
        )
    }

    // ---------------------------------------------------------------- lyrics

    fun parseLyrics(root: JsonObject): YtLyrics? {
        val timed = root.walk()
            .filter { it.isJsonObject && it.asJsonObject.has("timedLyricsData") }
            .mapNotNull { holder ->
                holder.asJsonObject.get("timedLyricsData")
                    ?.takeIf { value -> value.isJsonArray }
                    ?.asJsonArray
            }
            .firstOrNull()
        if (timed != null) {
            val lines = timed.mapNotNull { element ->
                val o = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val text = o.str("lyricLine") ?: return@mapNotNull null
                val cue = o.obj("cueRange")
                val start = cue?.str("startTimeMilliseconds")?.toLongOrNull() ?: 0L
                val end = cue?.str("endTimeMilliseconds")?.toLongOrNull() ?: 0L
                YtLyricLine(text = text, startMs = start, endMs = end)
            }.filter { it.text.isNotBlank() }
            if (lines.isNotEmpty()) {
                return YtLyrics(
                    lines = lines,
                    plain = lines.joinToString("\n") { it.text },
                    sourceLabel = root.walk()
                        .filter { it.isJsonObject && it.asJsonObject.has("sourceMessage") }
                        .mapNotNull { holder ->
                            holder.asJsonObject.get("sourceMessage")
                                ?.takeIf { value -> value.isJsonPrimitive }
                                ?.asString
                        }
                        .firstOrNull()
                )
            }
        }

        // Non-timed fallback: the lyrics page exposes a description shelf.
        val shelf = root.findFirstObject("musicDescriptionShelfRenderer") ?: return null
        val text = shelf.obj("description")?.text()?.takeIf { it.isNotBlank() } ?: return null
        return YtLyrics(
            lines = emptyList(),
            plain = text,
            sourceLabel = shelf.obj("footer")?.text()
        )
    }

    // ----------------------------------------------------------------- items

    fun parseItem(o: JsonObject): YtItem {
        val title = o.obj("title")?.text()
            ?: o.flexColumnText(0)
            ?: o.obj("headline")?.text()
            ?: ""

        val flex = o.arr("flexColumns")
        val subtitle = if (flex != null) {
            o.flexColumnText(1).orEmpty()
        } else {
            o.obj("subtitle")?.text()
                ?: o.obj("straplineTextOne")?.text()
                ?: ""
        }

        val durationMs = parseDurationFromText(subtitle)
        val year = Regex("""\b(19|20)\d{2}\b""").find(subtitle)?.value

        val videoId = o.findVideoId()
        val browseId = o.findBrowseId()
        val pageType = o.findPageType()

        val type = when {
            pageType == "MUSIC_PAGE_TYPE_ALBUM" -> YtItemType.ALBUM
            pageType == "MUSIC_PAGE_TYPE_ARTIST" -> YtItemType.ARTIST
            pageType == "MUSIC_PAGE_TYPE_PLAYLIST" -> YtItemType.PLAYLIST
            pageType == "MUSIC_PAGE_TYPE_PODCAST_EPISODE" -> YtItemType.EPISODE
            videoId != null -> YtItemType.SONG
            browseId?.startsWith("MPREb_") == true -> YtItemType.ALBUM
            browseId?.startsWith("UC") == true -> YtItemType.ARTIST
            browseId?.startsWith("VL") == true -> YtItemType.PLAYLIST
            else -> YtItemType.UNKNOWN
        }

        val thumbnail = o.obj("thumbnail")
            ?.findFirstObject("musicThumbnailRenderer")
            ?.thumbnailUrl()
            ?: o.obj("thumbnailRenderer")
                ?.findFirstObject("musicThumbnailRenderer")
                ?.thumbnailUrl()

        val explicit = o.walk().any {
            it.isJsonPrimitive && it.asJsonPrimitive.isString &&
                it.asString.contains("Explicit", ignoreCase = true)
        }

        return YtItem(
            type = type,
            title = title,
            subtitle = subtitle,
            videoId = videoId,
            browseId = browseId,
            thumbnail = thumbnail,
            durationMs = durationMs,
            year = year,
            explicit = explicit
        )
    }

    fun parseDurationFromText(text: String): Long {
        val match = Regex("""(\d{1,2}):(\d{2})(?::(\d{2}))?""").find(text) ?: return 0L
        val a = match.groupValues[1].toLongOrNull() ?: 0L
        val b = match.groupValues[2].toLongOrNull() ?: 0L
        val c = match.groupValues[3].toLongOrNull()
        return if (c != null) ((a * 60 + b) * 60 + c) * 1000 else (a * 60 + b) * 1000
    }
}

// ------------------------------------------------------------ JSON helpers

internal fun JsonElement.walk(): Sequence<JsonElement> = sequence {
    yield(this@walk)
    when {
        isJsonObject -> asJsonObject.entrySet().forEach { (_, value) ->
            yieldAll(value.walk())
        }
        isJsonArray -> asJsonArray.forEach { yieldAll(it.walk()) }
    }
}

internal fun JsonObject.findAll(key: String): List<JsonObject> =
    walk().filter { it.isJsonObject && it.asJsonObject.has(key) }
        .mapNotNull { it.asJsonObject.get(key)?.takeIf { v -> v.isJsonObject }?.asJsonObject }
        .toList()

internal fun JsonObject.findFirstObject(key: String): JsonObject? = findAll(key).firstOrNull()

internal fun JsonObject.obj(key: String): JsonObject? =
    get(key)?.takeIf { it.isJsonObject }?.asJsonObject

internal fun JsonObject.arr(key: String): JsonArray? =
    get(key)?.takeIf { it.isJsonArray }?.asJsonArray

internal fun JsonObject.str(key: String): String? =
    get(key)?.takeIf { it.isJsonPrimitive }?.asString

internal fun JsonObject.text(): String? = when {
    has("simpleText") -> str("simpleText")
    has("runs") -> arr("runs")?.joinToString("") { run ->
        run.takeIf { it.isJsonObject }?.asJsonObject?.str("text").orEmpty()
    }
    else -> null
}

internal fun JsonObject.flexColumnText(index: Int): String? {
    val columns = arr("flexColumns") ?: return null
    val column = columns.takeIf { it.size() > index }
        ?.get(index)
        ?.takeIf { it.isJsonObject }
        ?.asJsonObject
        ?: return null
    val renderer = column.obj("musicResponsiveListItemFlexColumnRenderer") ?: return null
    return renderer.obj("text")?.text()
}

internal fun JsonObject.findVideoId(): String? {
    // Play button overlay (most reliable), then navigation endpoints.
    findAll("musicPlayButtonRenderer").firstOrNull()
        ?.obj("playNavigationEndpoint")
        ?.findFirstObject("watchEndpoint")
        ?.str("videoId")
        ?.let { return it }

    obj("playlistItemData")?.str("videoId")?.let { return it }

    walk().forEach { element ->
        if (!element.isJsonObject) return@forEach
        val watch = element.asJsonObject.obj("watchEndpoint") ?: return@forEach
        watch.str("videoId")?.let { return it }
    }
    return null
}

internal fun JsonObject.findBrowseId(): String? {
    walk().forEach { element ->
        if (!element.isJsonObject) return@forEach
        val browse = element.asJsonObject.obj("browseEndpoint") ?: return@forEach
        browse.str("browseId")?.let { return it }
    }
    return null
}

internal fun JsonObject.findPageType(): String? {
    walk().forEach { element ->
        if (!element.isJsonObject) return@forEach
        val config = element.asJsonObject
            .obj("browseEndpointContextSupportedConfigs")
            ?.obj("browseEndpointContextMusicConfig")
            ?: return@forEach
        config.str("pageType")?.let { return it }
    }
    return null
}

internal fun JsonObject.thumbnailUrl(): String? {
    val thumbs = obj("thumbnail")?.arr("thumbnails")
        ?: arr("thumbnails")
        ?: return null
    return thumbs.mapNotNull { it.takeIf { e -> e.isJsonObject }?.asJsonObject?.str("url") }
        .lastOrNull()
}
