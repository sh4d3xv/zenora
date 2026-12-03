package com.zenora.music.data.remote.ytmusic

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YtMusicParserTest {

    private fun fixture(name: String): String =
        checkNotNull(javaClass.classLoader?.getResourceAsStream(name)) {
            "Missing fixture $name"
        }.bufferedReader().use { it.readText() }

    @Test
    fun parsesSearchFixture() {
        val root = JsonParser.parseString(fixture("yt_search.json")).asJsonObject
        val page = YtMusicParser.parseSearch(root)

        assertNotNull(page.topResult)
        assertTrue(page.sections.isNotEmpty())
        val items = page.allItems
        assertTrue(items.isNotEmpty())
        assertTrue(items.any { it.videoId != null })
        assertTrue(items.all { it.title.isNotBlank() })
    }

    @Test
    fun parsesPlaylistBrowseFixture() {
        val root = JsonParser.parseString(fixture("yt_playlist.json")).asJsonObject
        val page = YtMusicParser.parseBrowse(root)

        assertNotNull(page.header)
        assertTrue(page.header!!.title.isNotBlank())
        assertTrue(page.tracks.isNotEmpty())
        assertTrue(page.tracks.count { it.videoId != null } >= 3)
        assertTrue(page.tracks.first().durationMs >= 0L)
    }

    @Test
    fun parsesTimedLyricsFixture() {
        val root = JsonParser.parseString(fixture("yt_lyrics.json")).asJsonObject
        val lyrics = YtMusicParser.parseLyrics(root)

        assertNotNull(lyrics)
        assertEquals(8, lyrics!!.lines.size)
        assertEquals(0L, lyrics.lines.first().startMs)
        assertEquals("♪", lyrics.lines.first().text)
        assertTrue(lyrics.hasTimestamps)
    }

    @Test
    fun parsesDurationText() {
        assertEquals(232_000L, YtMusicParser.parseDurationFromText("3:52"))
        assertEquals(3_723_000L, YtMusicParser.parseDurationFromText("1:02:03"))
        assertEquals(0L, YtMusicParser.parseDurationFromText("no duration"))
    }
}
