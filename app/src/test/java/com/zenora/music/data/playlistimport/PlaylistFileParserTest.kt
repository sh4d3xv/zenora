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

    @Test
    fun parsesMetrolistStyleJsonWithNestedArtistsAndVideoId() {
        val rows = PlaylistFileParser.parse(
            """
            {
              "name": "Night drive",
              "tracks": [
                {
                  "title": "Blinding Lights",
                  "artists": [{"name": "The Weeknd"}],
                  "durationMs": 200040,
                  "videoId": "4NRXx6U8ABQ"
                },
                {
                  "title": "Midnight City",
                  "artist": "M83",
                  "duration": 243,
                  "url": "https://www.youtube.com/watch?v=dX3k_QDnzHE"
                }
              ]
            }
            """.trimIndent()
        )

        assertEquals(2, rows.size)
        assertEquals("Blinding Lights", rows[0].title)
        assertEquals("The Weeknd", rows[0].artist)
        assertEquals(200_040L, rows[0].durationMs)
        assertEquals("4NRXx6U8ABQ", rows[0].videoId)
        assertEquals("M83", rows[1].artist)
        assertEquals(243_000L, rows[1].durationMs)
        assertEquals("dX3k_QDnzHE", rows[1].videoId)
    }

    @Test
    fun parsesBareJsonArrayOfSongs() {
        val rows = PlaylistFileParser.parse(
            """
            [
              {"song": "One More Time", "artist": "Daft Punk"},
              {"name": "Around the World", "artist": "Daft Punk"}
            ]
            """.trimIndent()
        )
        assertEquals(2, rows.size)
        assertEquals("One More Time", rows[0].title)
        assertEquals("Around the World", rows[1].title)
    }

    @Test
    fun parsesTabSeparatedTextWithHeader() {
        val rows = PlaylistFileParser.parse(
            "title\tartist\talbum\nSong\tArtist\tAlbum"
        )
        assertEquals(1, rows.size)
        assertEquals("Song", rows[0].title)
        assertEquals("Artist", rows[0].artist)
        assertEquals("Album", rows[0].album)
    }

    @Test
    fun parsesPlainTextLinesAndStripsNumbering() {
        val rows = PlaylistFileParser.parse(
            """
            1. The Weeknd - Blinding Lights
            2) M83 - Midnight City
            Daft Punk - One More Time
            """.trimIndent()
        )
        assertEquals(3, rows.size)
        assertEquals("Blinding Lights", rows[0].title)
        assertEquals("The Weeknd", rows[0].artist)
        assertEquals("Midnight City", rows[1].title)
        assertEquals("M83", rows[1].artist)
        assertEquals("One More Time", rows[2].title)
    }

    @Test
    fun extractsVideoIdsFromEveryYoutubeUrlShape() {
        assertEquals("dQw4w9WgXcQ", PlaylistFileParser.extractVideoId("dQw4w9WgXcQ"))
        assertEquals(
            "dQw4w9WgXcQ",
            PlaylistFileParser.extractVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        )
        assertEquals(
            "dQw4w9WgXcQ",
            PlaylistFileParser.extractVideoId("https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=RD")
        )
        assertEquals(
            "dQw4w9WgXcQ",
            PlaylistFileParser.extractVideoId("https://youtu.be/dQw4w9WgXcQ?t=10")
        )
        assertEquals(null, PlaylistFileParser.extractVideoId("content://media/external/audio/media/42"))
    }

    @Test
    fun parsesHeaderlessCsvAsArtistThenTitle() {
        val rows = PlaylistFileParser.parse(
            """
            The Weeknd,Blinding Lights
            M83,Midnight City
            """.trimIndent()
        )
        assertEquals(2, rows.size)
        assertEquals("Blinding Lights", rows[0].title)
        assertEquals("The Weeknd", rows[0].artist)
    }
}
