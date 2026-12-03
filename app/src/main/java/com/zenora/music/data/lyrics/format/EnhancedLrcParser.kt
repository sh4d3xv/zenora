package com.zenora.music.data.lyrics.format

import com.zenora.music.data.lyrics.LyricLine
import com.zenora.music.data.lyrics.LyricWord
import com.zenora.music.data.lyrics.LyricsDocument

/**
 * Parser for enhanced ("A2") LRC, the format used by Musixmatch rich sync and
 * served by SimpMusic:
 *
 * ```
 * [00:27.39]<00:27.39>I <00:27.54>been <00:27.74>tryna <00:28.07>call
 * ```
 *
 * Adapted from BitChord's `EnhancedLrc` (GPL-3.0, see NOTICE.md), rewritten
 * for ZENORA's own lyric model with multi-timestamp lines, HTML entity
 * decoding and explicit end-time derivation.
 */
object EnhancedLrcParser {

    private val lineStamp =
        Regex("""^\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?](.*)$""")
    private val wordStamp =
        Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>([^<]*)""")

    fun parse(
        trackKey: String,
        raw: String,
        provider: String = "enhanced-lrc",
        sourceLabel: String? = null
    ): LyricsDocument {
        val rows = raw.replace("\r\n", "\n").replace('\r', '\n')
            .lineSequence()
            .mapNotNull { line ->
                val match = lineStamp.matchEntire(line.trim()) ?: return@mapNotNull null
                val lineTime = stampMs(match.groupValues[1], match.groupValues[2], match.groupValues[3])
                val body = match.groupValues[4]
                val words = wordStamp.findAll(body)
                    .map { word ->
                        LyricWord(
                            text = decodeEntities(word.groupValues[4]).trim(),
                            startMs = stampMs(word.groupValues[1], word.groupValues[2], word.groupValues[3])
                        )
                    }
                    .filter { it.text.isNotBlank() }
                    .toList()
                Row(lineTime, words)
            }
            .filter { it.words.isNotEmpty() }
            .sortedBy { it.timeMs }
            .toList()

        if (rows.isEmpty()) {
            return LyricsDocument(
                trackKey = trackKey,
                provider = provider,
                lines = emptyList(),
                plainLyrics = "",
                instrumental = false,
                sourceLabel = sourceLabel,
                format = "enhanced_lrc"
            )
        }

        val lines = rows.mapIndexed { index, row ->
            val nextLine = rows.getOrNull(index + 1)?.timeMs ?: 0L
            val words = row.words.mapIndexed { wordIndex, word ->
                val next = row.words.getOrNull(wordIndex + 1)?.startMs
                    ?: nextLine.takeIf { it > word.startMs }
                    ?: word.startMs
                word.copy(endMs = next.coerceAtLeast(word.startMs))
            }
            LyricLine(
                text = words.joinToString(" ") { it.text.trim() }.replace(Regex("\\s+"), " ").trim(),
                startMs = row.timeMs,
                endMs = nextLine,
                words = words
            )
        }

        return LyricsDocument(
            trackKey = trackKey,
            provider = provider,
            lines = lines,
            plainLyrics = lines.joinToString("\n") { it.text },
            instrumental = lines.all { it.text.isBlank() || it.text == "♪" },
            sourceLabel = sourceLabel,
            format = "enhanced_lrc"
        )
    }

    private fun stampMs(minutes: String, seconds: String, fraction: String): Long {
        val m = minutes.toLongOrNull() ?: 0L
        val s = seconds.toLongOrNull() ?: 0L
        val f = when (fraction.length) {
            0 -> 0L
            1 -> (fraction.toLongOrNull() ?: 0L) * 100
            2 -> (fraction.toLongOrNull() ?: 0L) * 10
            else -> fraction.take(3).toLongOrNull() ?: 0L
        }
        return ((m * 60) + s) * 1000 + f
    }

    /** Minimal entity decoding for provider responses that escape their text. */
    fun decodeEntities(text: String): String {
        if ('&' !in text) return text
        val numeric = Regex("""&#(x?)([0-9a-fA-F]+);""")
        var result = text.replace(numeric) { match ->
            val radix = if (match.groupValues[1].equals("x", true)) 16 else 10
            match.groupValues[2].toIntOrNull(radix)
                ?.takeIf { Character.isValidCodePoint(it) }
                ?.let { String(Character.toChars(it)) }
                ?: match.value
        }
        val named = mapOf(
            "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"",
            "apos" to "'", "nbsp" to " ", "#39" to "'"
        )
        result = result.replace(Regex("""&([a-zA-Z#0-9]+);""")) { match ->
            named[match.groupValues[1]] ?: match.value
        }
        return result
    }

    private data class Row(val timeMs: Long, val words: List<LyricWord>)
}
