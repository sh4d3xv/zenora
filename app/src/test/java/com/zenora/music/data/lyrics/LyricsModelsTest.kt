package com.zenora.music.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsModelsTest {

    private val document = LyricsDocument(
        trackKey = "youtube:abc",
        provider = "test",
        lines = listOf(
            LyricLine(
                text = "hello brave world",
                startMs = 1_000L,
                endMs = 3_000L,
                words = listOf(
                    LyricWord("hello", 1_000L, 1_400L),
                    LyricWord("brave", 1_400L, 1_900L),
                    LyricWord("world", 1_900L, 2_500L)
                )
            ),
            LyricLine(text = "second line", startMs = 3_000L, endMs = 5_000L)
        ),
        plainLyrics = "hello brave world\nsecond line",
        instrumental = false,
        sourceLabel = "Test",
        format = "enhanced_lrc"
    )

    @Test
    fun activeIndexFollowsLineStarts() {
        assertEquals(-1, document.activeIndex(0L))
        assertEquals(0, document.activeIndex(1_000L))
        assertEquals(0, document.activeIndex(2_999L))
        assertEquals(1, document.activeIndex(3_000L))
        assertEquals(1, document.activeIndex(60_000L))
    }

    @Test
    fun offsetShiftsActiveIndex() {
        val shifted = document.copy(offsetMs = 1_000L)
        assertEquals(0, shifted.activeIndex(0L))
        assertEquals(1, shifted.activeIndex(2_000L))
    }

    @Test
    fun activeWordIndexTracksWordBoundaries() {
        val line = document.lines[0]
        assertEquals(-1, document.activeWordIndex(line, 900L))
        assertEquals(0, document.activeWordIndex(line, 1_000L))
        assertEquals(0, document.activeWordIndex(line, 1_399L))
        assertEquals(1, document.activeWordIndex(line, 1_400L))
        assertEquals(2, document.activeWordIndex(line, 2_500L))
    }

    @Test
    fun wordTimingFlagsAreDerivedFromContent() {
        assertTrue(document.hasWordTiming)
        assertFalse(document.lines[1].hasWordTiming)
        assertFalse(document.copy(lines = document.lines.drop(1)).hasWordTiming)
    }
}
