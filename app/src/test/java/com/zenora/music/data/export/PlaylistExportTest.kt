package com.zenora.music.data.export

import com.zenora.music.domain.model.Track
import com.zenora.music.domain.model.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistExportTest {

    private fun track(
        id: String = "local:1",
        title: String = "Song, One",
        artist: String = "Artist",
        uri: String? = "file:///music/one.mp3"
    ) = Track(
        id = id,
        title = title,
        artist = artist,
        album = "Album",
        durationMs = 185_000L,
        uri = uri,
        artworkUri = null,
        source = TrackSource.LOCAL,
        externalUrl = null,
        playable = uri != null,
        dateAdded = 0L,
        trackNumber = 1,
        genre = null
    )

    @Test
    fun m3uIncludesHeaderExtinfAndLocation() {
        val output = PlaylistExport.toM3u("Road Trip", listOf(track()))

        assertTrue(output.startsWith("#EXTM3U\n"))
        assertTrue(output.contains("#PLAYLIST:Road Trip"))
        assertTrue(output.contains("#EXTINF:185,Artist - Song, One"))
        assertTrue(output.contains("file:///music/one.mp3"))
    }

    @Test
    fun csvQuotesCommasAndQuotes() {
        val output = PlaylistExport.toCsv(
            listOf(track(title = "Say \"Hello\", Again"))
        )

        assertTrue(output.startsWith("title,artist,album,duration_ms,source,url"))
        assertTrue(output.contains("\"Say \"\"Hello\"\", Again\""))
    }

    @Test
    fun parseCsvRoundTripsExport() {
        val output = PlaylistExport.toCsv(
            listOf(
                track(id = "a", title = "One, Two"),
                track(id = "b", title = "Three")
            )
        )

        val rows = PlaylistExport.parseCsv(output)

        assertEquals(2, rows.size)
        assertEquals("One, Two", rows[0]["title"])
        assertEquals("Three", rows[1]["title"])
        assertEquals("file:///music/one.mp3", rows[0]["url"])
    }

    @Test
    fun nonPlayableTrackFallsBackToExternalUrl() {
        val track = track(uri = null).copy(
            externalUrl = "https://music.youtube.com/watch?v=abc"
        )
        val output = PlaylistExport.toM3u("Mix", listOf(track))
        assertTrue(output.contains("https://music.youtube.com/watch?v=abc"))
    }
}
