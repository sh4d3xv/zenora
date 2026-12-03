package com.zenora.music.data.remote.spotifypublic

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyEmbedParserTest {

    private fun entity(name: String) = JsonParser.parseString(
        checkNotNull(javaClass.classLoader?.getResourceAsStream(name)) {
            "Missing fixture $name"
        }.bufferedReader().use { it.readText() }
    ).asJsonObject

    @Test
    fun parsesTrackEntity() {
        val parsed = SpotifyEmbedParser.parseEntity(entity("spotify_track.json"))

        assertEquals(SpotifyEntityType.TRACK, parsed.type)
        assertEquals("4cOdK2wGLETKBW3PvgPWqT", parsed.id)
        assertEquals("Never Gonna Give You Up", parsed.title)
        assertEquals("Rick Astley", parsed.subtitle)
        assertEquals(213_573L, parsed.durationMs)
        assertNotNull(parsed.artworkUrl)
        assertNotNull(parsed.previewUrl)
        assertEquals("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT", parsed.externalUrl)
    }

    @Test
    fun parsesPlaylistEntityWithTracks() {
        val parsed = SpotifyEmbedParser.parseEntity(entity("spotify_playlist.json"))

        assertEquals(SpotifyEntityType.PLAYLIST, parsed.type)
        assertTrue(parsed.tracks.isNotEmpty())
        assertTrue(parsed.tracks.all { it.id.isNotBlank() && it.title.isNotBlank() })
        assertTrue(parsed.tracks.first().durationMs > 0)
    }

    @Test
    fun parsesReferences() {
        assertEquals(
            SpotifyEntityType.TRACK to "4cOdK2wGLETKBW3PvgPWqT",
            SpotifyEmbedParser.parseReference("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT?si=x")
        )
        assertEquals(
            SpotifyEntityType.PLAYLIST to "37i9dQZF1DXcBWIGoYBM5M",
            SpotifyEmbedParser.parseReference("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M")
        )
        assertEquals(
            SpotifyEntityType.ALBUM to "abc123",
            SpotifyEmbedParser.parseReference("https://open.spotify.com/intl-id/album/abc123")
        )
        assertNull(SpotifyEmbedParser.parseReference("not a spotify link"))
    }
}
