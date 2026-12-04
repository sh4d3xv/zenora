package com.zenora.music.data.playlistimport

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistFileParserTest {

    @Test
    fun parsesExtendedM3uWithArtistAndDuration() {
        val rows = PlaylistFileParser.parseM3u(
            """
            #EXTM3U
            #PLAYLIST:Night drive
            #EXTINF:187,The Weeknd - Blinding Lights
            content://media/external/audio/media/42
            #EXTINF:200,Unknown
            content://media/external/audio/media/43
            """.trimIndent()
        )

        assertEquals(2, rows.size)
        assertEquals("Blinding Lights", rows[0].title)
        assertEquals("The Weeknd", rows[0].artist)
        assertEquals(187_000L, rows[0].durationMs)
        assertEquals("content://media/external/audio/media/42", rows[0].location)
        assertEquals("Unknown", rows[1].title)
        assertEquals("", rows[1].artist)
    }

    @Test
    fun fallsBackToTheFileNameWhenExtinfIsMissing() {
        val rows = PlaylistFileParser.parseM3u(
            """
            #EXTM3U
            content://media/external/audio/media/99
            """.trimIndent()
        )
        assertEquals(1, rows.size)
        assertEquals("99", rows[0].title)
    }

    @Test
    fun parsesCsvWithQuotedCommasAndSecondDurations() {
        val rows = PlaylistFileParser.parseCsv(
            """
            title,artist,album,duration,url
            "Hello, World",Artist,Album,187,content://media/1
            """.trimIndent()
        )

        assertEquals(1, rows.size)
        assertEquals("Hello, World", rows[0].title)
        assertEquals(187_000L, rows[0].durationMs)
        assertEquals("content://media/1", rows[0].location)
    }

    @Test
    fun parsesMillisecondDurationsWithoutScaling() {
        val rows = PlaylistFileParser.parseCsv(
            """
            title,artist,duration_ms
            Song,Artist,187000
            """.trimIndent()
        )
        assertEquals(187_000L, rows[0].durationMs)
    }

    @Test
    fun ignoresRowsWithoutATitle() {
        val rows = PlaylistFileParser.parseCsv(
            """
            title,artist
            ,Nobody
            Real Song,Artist
            """.trimIndent()
        )
        assertEquals(1, rows.size)
        assertTrue(rows[0].title == "Real Song")
    }
}
