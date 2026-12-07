package com.zenora.music.data.local.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "tracks",
    indices = [
        Index("source"),
        Index("album"),
        Index("artist"),
        Index(value = ["providerType", "providerId"])
    ]
)
data class TrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val uri: String?,
    val artworkUri: String?,
    val source: String,
    val externalUrl: String?,
    val playable: Boolean,
    val dateAdded: Long,
    val trackNumber: Int,
    val genre: String?,
    val providerId: String? = null,
    val providerType: String? = null
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val trackId: String,
    val addedAt: Long
)

@Entity(
    tableName = "history",
    indices = [Index("trackId"), Index("playedAt")]
)
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackId: String,
    val playedAt: Long
)

@Entity(
    tableName = "playlists",
    indices = [
        Index("source"),
        Index(value = ["providerType", "providerId"])
    ]
)
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String?,
    val coverUri: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val source: String,
    val remoteId: String?,
    val isImported: Boolean,
    val providerId: String? = null,
    val providerType: String? = null
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("playlistId"), Index("trackId")]
)
data class PlaylistTrackEntity(
    val playlistId: Long,
    val trackId: String,
    val position: Int,
    val addedAt: Long
)

data class AlbumSummary(
    val album: String,
    val artist: String,
    val artworkUri: String?,
    val trackCount: Int
)

data class ArtistSummary(
    val artist: String,
    val trackCount: Int,
    val artworkUri: String?
)

data class TopTrackRow(
    val trackId: String,
    val title: String,
    val artist: String,
    val plays: Int
)

data class TopArtistRow(
    val artist: String,
    val plays: Int
)

/** One history row joined with its track, used by the Replay aggregator. */
data class ReplayPlayRow(
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String?,
    val durationMs: Long,
    val playedAt: Long
)

/** A full track row plus when it was played, for the History screen. */
data class HistoryTrackRow(
    @Embedded val track: TrackEntity,
    val playedAt: Long
)

data class PlaylistSummary(
    val id: Long,
    val name: String,
    val description: String?,
    val coverUri: String?,
    val isImported: Boolean,
    val source: String,
    val trackCount: Int
)
