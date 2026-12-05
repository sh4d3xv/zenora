package com.zenora.music.data.scrobble

import com.zenora.music.domain.model.Track
import com.zenora.music.domain.model.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenBrainzPayloadTest {

    private fun track(
        title: String = "Starboy",
        artist: String = "The Weeknd",
        album: String = "Starboy",
        durationMs: Long = 230_000L
    ) = Track(
        id = "youtube:3_g2un5M350",
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        uri = null,
        artworkUri = null,
        source = TrackSource.YOUTUBE,
        externalUrl = null,
        playable = true,
        dateAdded = 0L,
        trackNumber = 0,
        genre = null,
        providerId = "3_g2un5M350"
    )

    @Test
    fun nowPlayingOmitsListenedAt() {
        val payload = ListenBrainzPayload.nowPlaying(track())
        assertEquals("playing_now", payload.get("listen_type").asString)
        val listen = payload.getAsJsonArray("payload")[0].asJsonObject
        assertFalse(listen.has("listened_at"))
        val metadata = listen.getAsJsonObject("track_metadata")
        assertEquals("The Weeknd", metadata.get("artist_name").asString)
        assertEquals("Starboy", metadata.get("track_name").asString)
        assertEquals("Starboy", metadata.get("release_name").asString)
        assertEquals(
            230_000L,
            metadata.getAsJsonObject("additional_info").get("duration_ms").asLong
        )
    }

    @Test
    fun singleIncludesListenedAtAndCoercesZero() {
        val payload = ListenBrainzPayload.single(track(), listenedAtSeconds = 0L)
        assertEquals("single", payload.get("listen_type").asString)
        val listen = payload.getAsJsonArray("payload")[0].asJsonObject
        assertEquals(1L, listen.get("listened_at").asLong)
    }

    @Test
    fun blankAlbumIsOmitted() {
        val payload = ListenBrainzPayload.nowPlaying(track(album = "  "))
        val metadata = payload.getAsJsonArray("payload")[0].asJsonObject
            .getAsJsonObject("track_metadata")
        assertFalse(metadata.has("release_name"))
    }

    @Test
    fun blankArtistFallsBackToUnknown() {
        val payload = ListenBrainzPayload.nowPlaying(track(artist = ""))
        val metadata = payload.getAsJsonArray("payload")[0].asJsonObject
            .getAsJsonObject("track_metadata")
        assertTrue(metadata.get("artist_name").asString.isNotBlank())
        assertEquals("Unknown artist", metadata.get("artist_name").asString)
    }
}
