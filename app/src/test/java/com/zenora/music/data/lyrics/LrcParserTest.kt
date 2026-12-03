package com.zenora.music.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun parsesTimestampsAndSorts() {
        val raw = """
            [00:12.50] Second line
            [00:02.00] First line
            [00:20.00] Third line
        """.trimIndent()

        val document = LrcParser.parse("track:1", raw)

        assertTrue(document.hasTimestamps)
        assertEquals(3, document.lines.size)
        assertEquals("First line", document.lines[0].text)
        assertEquals(2_000L, document.lines[0].startMs)
        assertEquals(12_500L, document.lines[1].startMs)
        assertEquals(12_500L, document.lines[0].endMs)
    }

    @Test
    fun supportsMultipleTimestampsOnOneLine() {
        val document = LrcParser.parse("track:2", "[00:10.00][00:30.00] Chorus")

        assertEquals(2, document.lines.size)
        assertEquals(10_000L, document.lines[0].startMs)
        assertEquals(30_000L, document.lines[1].startMs)
        assertEquals("Chorus", document.lines[0].text)
    }

    @Test
    fun readsOffsetTag() {
        val document = LrcParser.parse("track:3", "[offset:+450]\n[00:01.00] Hello")
        assertEquals(450L, document.offsetMs)
        assertEquals(1, document.lines.size)
    }

    @Test
    fun fallsBackToPlainText() {
        val document = LrcParser.parse("track:4", "Line one\nLine two\nLine three")

        assertFalse(document.hasTimestamps)
        assertEquals("Line one\nLine two\nLine three", document.plainLyrics)
    }

    @Test
    fun activeIndexHonoursOffset() {
        val document = LrcParser.parse(
            "track:5",
            "[00:10.00] One\n[00:20.00] Two\n[00:30.00] Three"
        ).copy(offsetMs = 2_000L)

        assertEquals(-1, document.activeIndex(0))
        assertEquals(0, document.activeIndex(8_500))
        assertEquals(1, document.activeIndex(18_500))
        assertEquals(2, document.activeIndex(28_500))
    }
}
