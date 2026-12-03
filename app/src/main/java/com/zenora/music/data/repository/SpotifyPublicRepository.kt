package com.zenora.music.data.repository

import com.zenora.music.data.local.dao.PlaylistDao
import com.zenora.music.data.local.dao.TrackDao
import com.zenora.music.data.local.entity.PlaylistEntity
import com.zenora.music.data.local.entity.PlaylistTrackEntity
import com.zenora.music.data.local.entity.TrackEntity
import com.zenora.music.data.remote.spotifypublic.SpotifyEmbedTrack
import com.zenora.music.data.remote.spotifypublic.SpotifyEntity
import com.zenora.music.data.remote.spotifypublic.SpotifyEntityType
import com.zenora.music.data.remote.spotifypublic.SpotifyPublicClient
import com.zenora.music.domain.model.Track
import com.zenora.music.domain.model.TrackSource
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Spotify catalogue access without a user login, used for pasted links and
 * public playlist import. The official Web API (SpotifyRepository) remains the
 * path for account data such as liked songs and private playlists.
 */
@Singleton
class SpotifyPublicRepository @Inject constructor(
    private val client: SpotifyPublicClient,
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao
) {

    suspend fun resolve(input: String): Result<SpotifyEntity> = withContext(Dispatchers.IO) {
        runCatching { client.resolve(input) }
    }

    /**
     * Saves a track, or imports an album/playlist. Returns a short summary
     * describing what happened.
     */
    suspend fun save(entity: SpotifyEntity): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            when (entity.type) {
                SpotifyEntityType.TRACK -> {
                    val track = entity.toTrack() ?: error("Spotify track metadata is incomplete")
                    trackDao.upsertAll(listOf(track.toEntity()))
                    "Saved “${track.title}” to your library"
                }
                SpotifyEntityType.ALBUM, SpotifyEntityType.PLAYLIST -> {
                    if (entity.tracks.isEmpty()) error("This Spotify collection has no public tracks")
                    val source = TrackSource.SPOTIFY.name
                    val remoteId = "spotify-public:${entity.type.name.lowercase()}:${entity.id}"
                    playlistDao.getByRemoteId(remoteId)?.let { playlistDao.deletePlaylist(it.id) }

                    val now = System.currentTimeMillis()
                    val playlistId = playlistDao.insertPlaylist(
                        PlaylistEntity(
                            name = entity.title,
                            description = entity.subtitle.ifBlank { null },
                            coverUri = entity.artworkUrl,
                            createdAt = now,
                            updatedAt = now,
                            source = source,
                            remoteId = remoteId,
                            isImported = true
                        )
                    )
                    entity.tracks.forEachIndexed { index, entry ->
                        val track = entry.toTrack(entity.artworkUrl) ?: return@forEachIndexed
                        trackDao.upsertAll(listOf(track.toEntity()))
                        playlistDao.addTrack(
                            PlaylistTrackEntity(
                                playlistId = playlistId,
                                trackId = track.id,
                                position = index,
                                addedAt = now
                            )
                        )
                    }
                    "Imported ${entity.tracks.size} tracks from “${entity.title}”"
                }
                SpotifyEntityType.ARTIST -> "This is an artist page; open it on Spotify to browse releases"
                else -> "This Spotify item cannot be imported"
            }
        }
    }

    private fun SpotifyEntity.toTrack(): Track? {
        if (id.isBlank() || title.isBlank()) return null
        return Track(
            id = "spotify:$id",
            title = title,
            artist = subtitle.ifBlank { "Spotify" },
            album = "",
            durationMs = durationMs,
            uri = null,
            artworkUri = artworkUrl,
            source = TrackSource.SPOTIFY,
            externalUrl = externalUrl,
            playable = false,
            dateAdded = System.currentTimeMillis(),
            trackNumber = 0,
            genre = null
        )
    }

    private fun SpotifyEmbedTrack.toTrack(artwork: String?): Track? {
        if (id.isBlank() || title.isBlank()) return null
        return Track(
            id = "spotify:$id",
            title = title,
            artist = artist.ifBlank { "Spotify" },
            album = "",
            durationMs = durationMs,
            uri = null,
            artworkUri = artwork,
            source = TrackSource.SPOTIFY,
            externalUrl = "https://open.spotify.com/track/$id",
            playable = false,
            dateAdded = System.currentTimeMillis(),
            trackNumber = 0,
            genre = null
        )
    }

    private fun Track.toEntity(): TrackEntity = TrackEntity(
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
        genre = genre
    )
}
