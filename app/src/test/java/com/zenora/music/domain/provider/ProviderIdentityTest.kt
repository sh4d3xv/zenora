package com.zenora.music.domain.provider

import com.zenora.music.domain.model.Track
import com.zenora.music.domain.model.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProviderIdentityTest {

    @Test
    fun legacyPrefixedIdsRecoverProviderAndUpstreamId() {
        assertEquals(ProviderType.SPOTIFY, ProviderType.fromTrackId("spotify:4uLU6hMCjMI75M1A2tKUQC"))
        assertEquals("4uLU6hMCjMI75M1A2tKUQC", ProviderType.upstreamId("spotify:4uLU6hMCjMI75M1A2tKUQC"))

        assertEquals(ProviderType.YOUTUBE, ProviderType.fromTrackId("youtube:dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", ProviderType.upstreamId("youtube:dQw4w9WgXcQ"))

        assertEquals(ProviderType.LOCAL, ProviderType.fromTrackId("local:42"))
        assertEquals("42", ProviderType.upstreamId("local:42"))
    }

    @Test
    fun unknownPrefixIsTreatedAsLocal() {
        assertEquals(ProviderType.LOCAL, ProviderType.fromTrackId("weird-id"))
        assertNull(ProviderType.upstreamId("weird-id"))
    }

    @Test
    fun sourceMappingRoundTrips() {
        TrackSource.entries.forEach { source ->
            assertEquals(source, ProviderType.fromSource(source).trackSource)
        }
    }

    @Test
    fun trackWithoutExplicitProviderFallsBackToSource() {
        val track = Track(
            id = "youtube:abc123",
            title = "Song",
            artist = "Artist",
            album = "",
            durationMs = 1_000L,
            uri = null,
            artworkUri = null,
            source = TrackSource.YOUTUBE,
            externalUrl = null,
            playable = false,
            dateAdded = 0L,
            trackNumber = 0,
            genre = null
        )
        assertEquals(ProviderType.YOUTUBE, track.resolvedProviderType)
        assertEquals("abc123", track.resolvedProviderId)
    }

    @Test
    fun explicitProviderWinsOverLegacyPrefix() {
        val track = Track(
            id = "spotify:abc",
            title = "Song",
            artist = "Artist",
            album = "",
            durationMs = 1_000L,
            uri = null,
            artworkUri = null,
            source = TrackSource.SPOTIFY,
            externalUrl = null,
            playable = false,
            dateAdded = 0L,
            trackNumber = 0,
            genre = null,
            providerId = "canonical-id",
            providerType = ProviderType.SPOTIFY
        )
        assertEquals("canonical-id", track.resolvedProviderId)
    }
}
