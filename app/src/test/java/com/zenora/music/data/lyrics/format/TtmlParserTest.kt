package com.zenora.music.data.lyrics.format

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TtmlParserTest {

    private val sample = """
        <?xml version="1.0" encoding="UTF-8"?>
        <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
          <body><div>
            <p begin="27.395" end="28.960" ttm:agent="v1">
              <span begin="27.395" end="27.549">I</span>
              <span begin="27.549" end="27.740">been</span>
              <span begin="27.740" end="28.960">call</span>
            </p>
            <p begin="00:29.000" end="00:30.500">
              <span begin="00:29.000" end="00:29.400">You</span>
              <span begin="00:29.400" end="00:30.000">up</span>
              <span ttm:role="x-translation" begin="00:29.000" end="00:30.000">Kamu bangun</span>
            </p>
          </div></body>
        </tt>
    """.trimIndent()

    @Test
    fun parsesLinesAndWordTimings() {
        val document = TtmlParser.parse("youtube:abc", sample)

        assertEquals(2, document.lines.size)
        assertEquals("I been call", document.lines[0].text)
        assertEquals(27_395L, document.lines[0].startMs)
        assertEquals(28_960L, document.lines[0].endMs)
        assertEquals(3, document.lines[0].words.size)
        assertEquals(27_549L, document.lines[0].words[0].endMs)
        assertEquals("ttml", document.format)
    }

    @Test
    fun skipsTranslationAndRomanizationRoles() {
        val document = TtmlParser.parse("youtube:abc", sample)
        assertEquals("You up", document.lines[1].text)
        assertTrue(document.lines[1].words.none { it.text.contains("Kamu") })
    }

    @Test
    fun parsesCommonTimeFormats() {
        assertEquals(27_395L, TtmlParser.timeMs("27.395"))
        assertEquals(27_395L, TtmlParser.timeMs("00:27.395"))
        assertEquals(3_627_395L, TtmlParser.timeMs("01:00:27.395"))
        assertEquals(1_500L, TtmlParser.timeMs("1.5s"))
        assertEquals(2_000L, TtmlParser.timeMs("2000ms"))
        assertNull(TtmlParser.timeMs(""))
        assertNull(TtmlParser.timeMs("not-a-time"))
    }

    @Test
    fun malformedTtmlReturnsEmptyDocumentInsteadOfThrowing() {
        val document = TtmlParser.parse("youtube:abc", "<tt><body><p begin=")
        assertTrue(document.lines.isEmpty())
    }

    @Test
    fun detectsTtmlDocuments() {
        assertTrue(TtmlParser.looksLikeTtml(sample))
        assertTrue(!TtmlParser.looksLikeTtml("[00:01.00]plain lrc"))
    }
}
