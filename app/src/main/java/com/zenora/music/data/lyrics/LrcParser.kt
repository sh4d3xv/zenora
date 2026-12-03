package com.zenora.music.data.lyrics

import com.zenora.music.data.lyrics.format.EnhancedLrcParser

/**
 * Parser for LRC / synchronized lyric text.
 *
 * Supports multiple timestamps per line, `mm:ss.xx` and `mm:ss.xxx`, the
 * `[offset:±ms]` tag, word-level enhanced LRC, and plain-text fallback when no
 * timestamps are present.
 */
object LrcParser {

    private val timestamp = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val metadata = Regex("""^\[(ar|ti|al|by|offset|length):(.*)]$""", RegexOption.IGNORE_CASE)
    private val wordStamp = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")

    fun parse(trackKey: String, raw: String, provider: String = "lrc", sourceLabel: String? = null): LyricsDocument {
        if (wordStamp.containsMatchIn(raw)) {
            val enhanced = EnhancedLrcParser.parse(trackKey, raw, provider, sourceLabel)
            if (enhanced.lines.isNotEmpty()) return enhanced
        }
        val text = raw.replace("\r\n", "\n").replace('\r', '\n')
        val offsetTag = Regex("""\[offset:\s*([+-]?\d+)]""", RegexOption.IGNORE_CASE)
            .find(text)
            ?.groupValues?.getOrNull(1)
            ?.toLongOrNull()
            ?: 0L

        val lines = mutableListOf<LyricLine>()
        var sawTimestamp = false

        text.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            if (metadata.matches(trimmed) && !timestamp.containsMatchIn(trimmed)) return@forEach

            val stamps = timestamp.findAll(trimmed).toList()
            if (stamps.isEmpty()) return@forEach

            sawTimestamp = true
            val content = trimmed.substring(stamps.last().range.last + 1).trim()
            if (content.isEmpty()) return@forEach

            stamps.forEach { match ->
                val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                val fractionRaw = match.groupValues[3]
                val fraction = when (fractionRaw.length) {
                    0 -> 0L
                    1 -> fractionRaw.toLongOrNull()?.times(100) ?: 0L
                    2 -> fractionRaw.toLongOrNull()?.times(10) ?: 0L
                    else -> fractionRaw.take(3).toLongOrNull() ?: 0L
                }
                lines += LyricLine(
                    text = content,
                    startMs = ((minutes * 60) + seconds) * 1000 + fraction
                )
            }
        }

        val ordered = lines.sortedBy { it.startMs }.distinctBy { it.startMs to it.text }
        val sorted = ordered.mapIndexed { index, line ->
            line.copy(endMs = ordered.getOrNull(index + 1)?.startMs ?: 0L)
        }

        if (!sawTimestamp || sorted.isEmpty()) {
            val plain = text.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !metadata.matches(it) }
                .joinToString("\n")
            return LyricsDocument(
                trackKey = trackKey,
                provider = provider,
                lines = emptyList(),
                plainLyrics = plain,
                instrumental = plain.isBlank(),
                sourceLabel = sourceLabel,
                offsetMs = offsetTag,
                format = "plain"
            )
        }

        return LyricsDocument(
            trackKey = trackKey,
            provider = provider,
            lines = sorted,
            plainLyrics = sorted.joinToString("\n") { it.text },
            instrumental = sorted.all { it.text.isBlank() || it.text == "♪" },
            sourceLabel = sourceLabel,
            offsetMs = offsetTag,
            format = "lrc"
        )
    }
}
