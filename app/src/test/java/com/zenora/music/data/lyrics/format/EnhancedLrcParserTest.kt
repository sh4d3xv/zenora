package com.zenora.music.data.lyrics.format

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhancedLrcParserTest {

    @Test
    fun parsesWordTimingsAndLineText() {
        val document = EnhancedLrcParser.parse(
            trackKey = "youtube:abc",
            raw = """
                [00:27.39]<00:27.39>I <00:27.54>been <00:27.74>tryna <00:28.07>call
                [00:29.00]<00:29.00>You <00:29.30>up
            """.trimIndent()
        )

        assertEquals(2, document.lines.size)
        assertEquals("I been tryna call", document.lines[0].text)
        assertEquals(27_390L, document.lines[0].startMs)
        assertEquals(29_000L, document.lines[0].endMs)
        assertEquals(4, document.lines[0].words.size)
        assertEquals(27_390L, document.lines[0].words[0].startMs)
        assertEquals(27_540L, document.lines[0].words[0].endMs)
        assertEquals("enhanced_lrc", document.format)
        assertTrue(document.lines[1].words.isNotEmpty())
    }

    @Test
    fun decodesHtmlEntitiesFromRichSync() {
        val document = EnhancedLrcParser.parse(
            trackKey = "youtube:x",
            raw = "[00:01.00]<00:01.00>Rock &amp; Roll <00:02.00>&#39;til"
        )
        assertEquals("Rock & Roll 'til", document.lines.single().text)
        assertEquals("Rock & Roll", document.lines.single().words[0].text)
    }

    @Test
    fun plainLrcProducesNoLinesSoCallerCanFallBack() {
        val document = EnhancedLrcParser.parse(
            trackKey = "local:1",
            raw = "[00:10.00]Just a normal line"
        )
        assertTrue(document.lines.isEmpty())
    }

    @Test
    fun lastWordOfLineEndsAtNextLineStart() {
        val document = EnhancedLrcParser.parse(
            trackKey = "youtube:x",
            raw = """
                [00:01.00]<00:01.00>one <00:01.50>two
                [00:03.00]<00:03.00>three
            """.trimIndent()
        )
        assertEquals(3_000L, document.lines[0].words.last().endMs)
    }
}
