package com.zenora.music.data.local

import com.zenora.music.data.local.entity.AlbumSummary
import com.zenora.music.data.local.entity.ArtistSummary
import com.zenora.music.data.local.entity.HistoryTrackRow
import com.zenora.music.data.local.entity.PlaylistEntity
import com.zenora.music.data.local.entity.PlaylistSummary
import com.zenora.music.data.local.entity.TopArtistRow
import com.zenora.music.data.local.entity.TopTrackRow
import com.zenora.music.data.local.entity.TrackEntity
import com.zenora.music.domain.model.Album
import com.zenora.music.domain.model.Artist
import com.zenora.music.domain.model.HistoryEntry
import com.zenora.music.domain.model.Playlist
import com.zenora.music.domain.model.TopArtist
import com.zenora.music.domain.model.TopTrack
import com.zenora.music.domain.model.Track
import com.zenora.music.domain.model.TrackSource
import com.zenora.music.domain.provider.ProviderType

fun TrackEntity.toDomain(): Track = Track(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    uri = uri,
    artworkUri = artworkUri,
    source = runCatching { TrackSource.valueOf(source) }.getOrDefault(TrackSource.LOCAL),
    externalUrl = externalUrl,
    playable = playable,
    dateAdded = dateAdded,
    trackNumber = trackNumber,
    genre = genre,
    providerId = providerId,
    providerType = ProviderType.fromId(providerType)
)

fun HistoryTrackRow.toHistoryEntry(): HistoryEntry = HistoryEntry(
    track = track.toDomain(),
    playedAt = playedAt
)

fun Track.toEntity(): TrackEntity = TrackEntity(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    uri = uri,
    artworkUri = artworkUri,
    source = source.name,
    externalUrl = externalUrl,
    playable = playable,
    dateAdded = dateAdded,
    trackNumber = trackNumber,
    genre = genre,
    providerId = resolvedProviderId.takeIf { resolvedProviderType != ProviderType.LOCAL },
    providerType = resolvedProviderType.name
)

fun AlbumSummary.toDomain(): Album = Album(
    name = album,
    artist = artist,
    artworkUri = artworkUri,
    trackCount = trackCount
)

fun ArtistSummary.toDomain(): Artist = Artist(
    name = artist,
    trackCount = trackCount,
    artworkUri = artworkUri
)

fun PlaylistSummary.toDomain(): Playlist = Playlist(
    id = id,
    name = name,
    description = description,
    coverUri = coverUri,
    trackCount = trackCount,
    isImported = isImported,
    source = runCatching { TrackSource.valueOf(source) }.getOrDefault(TrackSource.LOCAL),
    providerType = ProviderType.fromSource(
        runCatching { TrackSource.valueOf(source) }.getOrDefault(TrackSource.LOCAL)
    )
)

fun PlaylistEntity.toDomain(trackCount: Int = 0): Playlist = Playlist(
    id = id,
    name = name,
    description = description,
    coverUri = coverUri,
    trackCount = trackCount,
    isImported = isImported,
    source = runCatching { TrackSource.valueOf(source) }.getOrDefault(TrackSource.LOCAL),
    providerId = providerId ?: remoteId,
    providerType = ProviderType.fromId(providerType)
)

fun TopTrackRow.toDomain(): TopTrack = TopTrack(
    trackId = trackId,
    title = title,
    artist = artist,
    plays = plays
)

fun TopArtistRow.toDomain(): TopArtist = TopArtist(
    artist = artist,
    plays = plays
)
