package com.zenora.music.data.repository

import android.net.Uri
import com.zenora.music.data.auth.SpotifyAuthManager
import com.zenora.music.data.local.dao.PlaylistDao
import com.zenora.music.data.local.dao.TrackDao
import com.zenora.music.data.local.entity.PlaylistEntity
import com.zenora.music.data.local.entity.PlaylistTrackEntity
import com.zenora.music.data.local.entity.TrackEntity
import com.zenora.music.data.prefs.SettingsRepository
import com.zenora.music.data.remote.IntegrationConfig
import com.zenora.music.data.remote.spotify.SpotifyApi
import com.zenora.music.data.remote.spotify.SpotifyPlaylist
import com.zenora.music.data.remote.spotify.SpotifyTrack
import com.zenora.music.domain.provider.ProviderType
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class SpotifyImportSummary(
    val playlists: Int,
    val tracks: Int
)

@Singleton
class SpotifyRepository @Inject constructor(
    private val api: SpotifyApi,
    private val authManager: SpotifyAuthManager,
    private val settingsRepository: SettingsRepository,
    private val integrationConfig: IntegrationConfig,
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao
) {
    fun isConnected(): Boolean = authManager.isConnected()

    suspend fun connect(): Result<Unit> {
        val clientId = integrationConfig.spotifyClientId()
        if (clientId.isBlank()) {
            return Result.failure(
                IllegalStateException(
                    "Spotify is not configured. The app owner must provide a Client ID."
                )
            )
        }
        return authManager.launchAuthorization(clientId)
    }

    suspend fun handleRedirect(uri: Uri): Result<Unit> = authManager.handleRedirect(uri)

    suspend fun disconnect() {
        authManager.disconnect()
        settingsRepository.setSpotifyConnected(false)
        playlistDao.deleteBySource("SPOTIFY")
    }

    suspend fun importLibrary(): Result<SpotifyImportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val clientId = integrationConfig.spotifyClientId()
            if (clientId.isBlank()) error("Spotify is not configured on this build")
            val token = authManager.validAccessToken(clientId)
                ?: error("Spotify session expired. Reconnect the account.")
            val auth = "Bearer $token"

            val allPlaylistTracks = mutableListOf<TrackEntity>()
            var importedPlaylists = 0

            fetchAllPlaylists(auth).forEach { playlist ->
                val playlistId = playlist.id ?: return@forEach
                val name = playlist.name ?: return@forEach
                val remoteTracks = fetchAllPlaylistTracks(auth, playlistId)

                val entities = remoteTracks.mapNotNull { it.track?.toEntity() }
                if (entities.isEmpty()) return@forEach

                allPlaylistTracks += entities
                val localId = upsertPlaylist(
                    remoteId = "spotify:$playlistId",
                    name = name,
                    description = playlist.description,
                    coverUri = playlist.images?.maxByOrNull { it.width ?: 0 }?.url
                )
                replaceMembership(localId, entities)
                importedPlaylists++
            }

            val savedEntities = fetchAllSavedTracks(auth).mapNotNull { it.track?.toEntity() }
            if (savedEntities.isNotEmpty()) {
                allPlaylistTracks += savedEntities
                val localId = upsertPlaylist(
                    remoteId = "spotify:liked",
                    name = "Spotify Liked Songs",
                    description = "Imported from your Spotify library",
                    coverUri = null
                )
                replaceMembership(localId, savedEntities)
                importedPlaylists++
            }

            if (allPlaylistTracks.isNotEmpty()) {
                trackDao.upsertAll(allPlaylistTracks.distinctBy { it.id })
            }
            settingsRepository.setSpotifyConnected(true)
            SpotifyImportSummary(
                playlists = importedPlaylists,
                tracks = allPlaylistTracks.distinctBy { it.id }.size
            )
        }
    }

    // ------------------------------------------------------- sync helpers

    /**
     * Keeps the local playlist id stable across imports. Local edits such as a
     * favourite or a saved position keep pointing at the same row; only the
     * membership list is rebuilt from the remote order.
     */
    private suspend fun upsertPlaylist(
        remoteId: String,
        name: String,
        description: String?,
        coverUri: String?
    ): Long {
        val now = System.currentTimeMillis()
        val existing = playlistDao.getByRemoteId(remoteId)
        if (existing != null) {
            playlistDao.updatePlaylist(existing.id, name, description, coverUri, now)
            playlistDao.clearTracks(existing.id)
            return existing.id
        }
        return playlistDao.insertPlaylist(
            PlaylistEntity(
                name = name,
                description = description,
                coverUri = coverUri,
                createdAt = now,
                updatedAt = now,
                source = ProviderType.SPOTIFY.name,
                remoteId = remoteId,
                isImported = true,
                providerId = remoteId.substringAfter(':'),
                providerType = ProviderType.SPOTIFY.name
            )
        )
    }

    private suspend fun replaceMembership(playlistId: Long, entities: List<TrackEntity>) {
        val now = System.currentTimeMillis()
        entities.distinctBy { it.id }.forEachIndexed { index, track ->
            playlistDao.addTrack(
                PlaylistTrackEntity(
                    playlistId = playlistId,
                    trackId = track.id,
                    position = index,
                    addedAt = now
                )
            )
        }
    }

    private suspend fun fetchAllPlaylists(auth: String): List<SpotifyPlaylist> {
        val result = mutableListOf<SpotifyPlaylist>()
        var offset = 0
        while (offset < MAX_PLAYLISTS) {
            val page = api.playlists(auth, limit = PAGE, offset = offset)
            val items = page.items.orEmpty()
            if (items.isEmpty()) break
            result += items
            offset += items.size
            val total = page.total ?: break
            if (offset >= total) break
        }
        return result
    }

    private suspend fun fetchAllPlaylistTracks(
        auth: String,
        playlistId: String
    ): List<com.zenora.music.data.remote.spotify.SpotifyPlaylistTrack> {
        val result = mutableListOf<com.zenora.music.data.remote.spotify.SpotifyPlaylistTrack>()
        var offset = 0
        while (offset < MAX_TRACKS_PER_PLAYLIST) {
            val page = runCatching {
                api.playlistTracks(auth, playlistId, limit = MAX_PAGE, offset = offset)
            }.getOrNull() ?: break
            val items = page.items.orEmpty()
            if (items.isEmpty()) break
            result += items
            offset += items.size
            val total = page.total ?: break
            if (offset >= total) break
        }
        return result
    }

    private suspend fun fetchAllSavedTracks(
        auth: String
    ): List<com.zenora.music.data.remote.spotify.SpotifySavedTrack> {
        val result = mutableListOf<com.zenora.music.data.remote.spotify.SpotifySavedTrack>()
        var offset = 0
        while (offset < MAX_LIKED) {
            val page = runCatching {
                api.savedTracks(auth, limit = PAGE, offset = offset)
            }.getOrNull() ?: break
            val items = page.items.orEmpty()
            if (items.isEmpty()) break
            result += items
            offset += items.size
            val total = page.total ?: break
            if (offset >= total) break
        }
        return result
    }

    private fun SpotifyTrack.toEntity(): TrackEntity? {
        val trackId = id ?: return null
        val title = name ?: return null
        return TrackEntity(
            id = "spotify:$trackId",
            title = title,
            artist = artists?.mapNotNull { it.name }?.joinToString(", ").orEmpty(),
            album = album?.name.orEmpty(),
            durationMs = durationMs ?: 0L,
            uri = null,
            artworkUri = album?.images?.maxByOrNull { it.width ?: 0 }?.url,
            source = "SPOTIFY",
            externalUrl = externalUrls?.get("spotify")
                ?: "https://open.spotify.com/track/$trackId",
            playable = false,
            dateAdded = System.currentTimeMillis(),
            trackNumber = 0,
            genre = null,
            providerId = trackId,
            providerType = ProviderType.SPOTIFY.name
        )
    }

    private companion object {
        const val PAGE = 50
        const val MAX_PAGE = 100
        const val MAX_PLAYLISTS = 400
        const val MAX_TRACKS_PER_PLAYLIST = 2_000
        const val MAX_LIKED = 2_000
    }
}
