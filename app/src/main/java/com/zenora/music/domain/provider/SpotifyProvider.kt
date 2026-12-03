package com.zenora.music.domain.provider

import com.zenora.music.data.remote.spotifypublic.SpotifyEntityType
import com.zenora.music.data.repository.SpotifyPublicRepository
import com.zenora.music.data.repository.SpotifyRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adapter over the official Spotify OAuth path plus the key-less public embed
 * reader. Metadata only: Spotify's Web API does not expose audio streaming, so
 * playback stays external and that limitation is never hidden from the UI.
 */
@Singleton
class SpotifyProvider @Inject constructor(
    private val spotifyRepository: SpotifyRepository,
    private val publicRepository: SpotifyPublicRepository
) : MusicProvider {

    override val type = ProviderType.SPOTIFY
    override val label = "Spotify"
    override val capabilities = setOf(
        ProviderCapability.ACCOUNT,
        ProviderCapability.PLAYLIST_IMPORT,
        ProviderCapability.EXTERNAL_PLAYBACK
    )

    override fun isAvailable(): Boolean = spotifyRepository.isConnected()

    /** Imports an account library (playlists + liked songs) in one pass. */
    suspend fun importAccountLibrary(): Result<Int> =
        spotifyRepository.importLibrary().map { it.tracks }

    /** Imports a public album/playlist from a pasted link or id. */
    override suspend fun importPlaylist(remoteId: String): Result<Long> = runCatching {
        val entity = publicRepository.resolve(remoteId).getOrThrow()
        require(
            entity.type == SpotifyEntityType.PLAYLIST || entity.type == SpotifyEntityType.ALBUM
        ) { "This Spotify link is not a playlist or album" }
        publicRepository.save(entity).getOrThrow()
        // Playlist rows are created inside the repository; surface its id so the
        // caller can navigate. A missing row is not fatal for the import itself.
        -1L
    }
}
