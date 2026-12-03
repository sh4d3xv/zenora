package com.zenora.music.data.lyrics.format

import com.zenora.music.data.lyrics.LyricLine
import com.zenora.music.data.lyrics.LyricWord
import com.zenora.music.data.lyrics.LyricsDocument
import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource

/**
 * Reader for Apple Music style TTML lyrics, where every sung line is a `<p>`
 * and each syllable is a `<span>` with its own begin/end.
 *
 * Adapted from BitChord's `TtmlLyrics` (GPL-3.0, see NOTICE.md), reduced to
 * the timing model ZENORA renders and hardened against external entities.
 */
object TtmlParser {

    private val skippedRoles = setOf("x-translation", "x-roman", "translation", "romanization")

    fun parse(
        trackKey: String,
        raw: String,
        provider: String = "ttml",
        sourceLabel: String? = null
    ): LyricsDocument {
        val document = runCatching {
            builder().newDocumentBuilder().parse(InputSource(StringReader(raw)))
        }.getOrNull()
            ?: return empty(trackKey, provider, sourceLabel)

        val paragraphs = document.getElementsByTagName("p")
        val parsed = buildList {
            for (index in 0 until paragraphs.length) {
                val element = paragraphs.item(index) as? Element ?: continue
                val start = timeMs(element.getAttribute("begin")) ?: continue
                val end = timeMs(element.getAttribute("end")) ?: 0L
                val words = wordsOf(element)
                val text = if (words.isEmpty()) {
                    element.textContent.orEmpty().replace(Regex("\\s+"), " ").trim()
                } else {
                    words.joinToString(" ") { it.text }.replace(Regex("\\s+"), " ").trim()
                }
                if (text.isBlank()) continue
                add(Line(start, end, text, words))
            }
        }.sortedBy { it.startMs }

        if (parsed.isEmpty()) return empty(trackKey, provider, sourceLabel)

        val lines = parsed.mapIndexed { index, line ->
            val nextStart = parsed.getOrNull(index + 1)?.startMs ?: 0L
            val lineEnd = line.endMs.takeIf { it > line.startMs }
                ?: nextStart.takeIf { it > line.startMs }
                ?: 0L
            val words = line.words.mapIndexed { wordIndex, word ->
                val nextWord = line.words.getOrNull(wordIndex + 1)?.startMs
                val end = word.endMs.takeIf { it >= word.startMs }
                    ?: nextWord
                    ?: lineEnd
                    ?: word.startMs
                word.copy(endMs = end)
            }
            LyricLine(
                text = line.text,
                startMs = line.startMs,
                endMs = lineEnd,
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
            format = "ttml"
        )
    }

    fun looksLikeTtml(raw: String): Boolean =
        raw.contains("<tt", ignoreCase = true) &&
            (raw.contains("ttml", ignoreCase = true) || raw.contains("<p ", ignoreCase = true))

    private fun wordsOf(paragraph: Element): List<LyricWord> {
        val words = mutableListOf<LyricWord>()
        var pendingSpace = true
        val nodes = paragraph.childNodes
        for (index in 0 until nodes.length) {
            val node = nodes.item(index)
            when (node.nodeType) {
                Node.TEXT_NODE -> {
                    // TTML separates spans with whitespace text nodes; treat any
                    // text node as a word boundary so "I" + "been" stay apart.
                    pendingSpace = true
                }
                Node.ELEMENT_NODE -> {
                    val element = node as Element
                    if (isSkipped(element)) continue
                    val text = element.textContent.orEmpty()
                    if (text.isBlank()) {
                        pendingSpace = true
                        continue
                    }
                    val start = timeMs(element.getAttribute("begin"))
                    if (start == null) {
                        // Untimed wrapper: keep its text as part of the line.
                        if (words.isEmpty() || pendingSpace) {
                            words += LyricWord(text.trim(), 0L)
                        } else {
                            words[words.lastIndex] = words.last().copy(
                                text = words.last().text + text.trim()
                            )
                        }
                        pendingSpace = false
                        continue
                    }
                    val end = timeMs(element.getAttribute("end")) ?: start
                    if (words.isEmpty() || pendingSpace) {
                        words += LyricWord(text.trim(), start, end)
                    } else {
                        val previous = words.last()
                        words[words.lastIndex] = previous.copy(
                            text = previous.text + text.trim(),
                            endMs = end
                        )
                    }
                    pendingSpace = false
                }
            }
        }
        return words.filter { it.startMs > 0L || words.size == 1 }
            .ifEmpty { emptyList() }
    }

    private fun isSkipped(element: Element): Boolean {
        val attributes = element.attributes
        for (index in 0 until attributes.length) {
            val attribute = attributes.item(index)
            if (attribute.nodeName.contains("role", ignoreCase = true)) {
                val value = attribute.nodeValue.orEmpty().lowercase()
                if (skippedRoles.any { value.contains(it) }) return true
            }
        }
        return false
    }

    /** Parses `hh:mm:ss.mmm`, `mm:ss.mmm`, `ss.mmm`, with optional unit suffix. */
    fun timeMs(raw: String): Long? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        if (value.endsWith("ms")) {
            return value.dropLast(2).trim().toDoubleOrNull()?.toLong()
        }
        if (value.endsWith("h")) {
            return value.dropLast(1).trim().toDoubleOrNull()?.times(3_600_000)?.toLong()
        }
        if (value.endsWith("m")) {
            return value.dropLast(1).trim().toDoubleOrNull()?.times(60_000)?.toLong()
        }
        if (value.endsWith("s")) {
            return value.dropLast(1).trim().toDoubleOrNull()?.times(1_000)?.toLong()
        }
        if (value.endsWith("f")) {
            return value.dropLast(1).trim().toDoubleOrNull()?.times(16.6667)?.toLong()
        }

        val parts = value.split(':')
        return when (parts.size) {
            1 -> parts[0].toDoubleOrNull()?.times(1_000)?.toLong()
            2 -> secondsAndFraction(parts[0], parts[1])
            3 -> {
                val hours = parts[0].toLongOrNull() ?: return null
                (secondsAndFraction(parts[1], parts[2]) ?: return null) + hours * 3_600_000
            }
            else -> null
        }
    }

    private fun secondsAndFraction(minutes: String, seconds: String): Long? {
        val m = minutes.toLongOrNull() ?: return null
        val s = seconds.toDoubleOrNull() ?: return null
        return m * 60_000 + (s * 1_000).toLong()
    }

    private fun builder(): DocumentBuilderFactory = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
        isExpandEntityReferences = false
        runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
    }

    private fun empty(trackKey: String, provider: String, sourceLabel: String?) = LyricsDocument(
        trackKey = trackKey,
        provider = provider,
        lines = emptyList(),
        plainLyrics = "",
        instrumental = false,
        sourceLabel = sourceLabel,
        format = "ttml"
    )

    private data class Line(
        val startMs: Long,
        val endMs: Long,
        val text: String,
        val words: List<LyricWord>
    )
}
