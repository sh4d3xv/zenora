package com.zenora.music.domain.model

import com.zenora.music.domain.provider.ProviderType

enum class TrackSource { LOCAL, SPOTIFY, YOUTUBE }

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val uri: String?,
    val artworkUri: String?,
    val source: TrackSource,
    val externalUrl: String?,
    val playable: Boolean,
    val dateAdded: Long,
    val trackNumber: Int,
    val genre: String?,
    /** Upstream id (`videoId`, Spotify track id). Null for local files. */
    val providerId: String? = null,
    /** Explicit provider; falls back to [source] for rows created before v3. */
    val providerType: ProviderType? = null
) {
    val isLocal: Boolean get() = source == TrackSource.LOCAL
    val artistOrUnknown: String get() = artist.ifBlank { "Unknown artist" }
    val albumOrUnknown: String get() = album.ifBlank { "Unknown album" }
    val resolvedProviderType: ProviderType get() = providerType ?: ProviderType.fromSource(source)
    val resolvedProviderId: String
        get() = providerId ?: ProviderType.upstreamId(id) ?: id
}

data class Album(
    val name: String,
    val artist: String,
    val artworkUri: String?,
    val trackCount: Int
)

data class Artist(
    val name: String,
    val trackCount: Int,
    val artworkUri: String?
)

data class Playlist(
    val id: Long,
    val name: String,
    val description: String?,
    val coverUri: String?,
    val trackCount: Int,
    val isImported: Boolean,
    val source: TrackSource,
    /** Stable upstream playlist id, used for idempotent sync. */
    val providerId: String? = null,
    val providerType: ProviderType? = null
) {
    val resolvedProviderType: ProviderType get() = providerType ?: ProviderType.fromSource(source)
}

data class TopTrack(
    val trackId: String,
    val title: String,
    val artist: String,
    val plays: Int
)

data class TopArtist(
    val artist: String,
    val plays: Int
)

data class ListeningStats(
    val totalPlays: Int = 0,
    val listeningMs: Long = 0,
    val localTracks: Int = 0,
    val favorites: Int = 0,
    val playlists: Int = 0
)

/** A played track and when it was played, newest first in the History screen. */
data class HistoryEntry(
    val track: Track,
    val playedAt: Long
)

data class ImportedService(
    val id: String,
    val name: String,
    val connected: Boolean,
    val detail: String
)
