package com.zenora.music.domain.provider

import com.zenora.music.data.remote.ytmusic.YtItem
import com.zenora.music.data.remote.ytmusic.YtItemType
import com.zenora.music.data.repository.YtMusicRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Adapter over the isolated YouTube Music catalogue client. Every YouTube
 * specific class stays inside `data.remote.ytmusic`; this adapter only exposes
 * the neutral [MusicProvider] shape.
 */
@Singleton
class YouTubeMusicProvider @Inject constructor(
    private val repository: YtMusicRepository
) : MusicProvider {

    override val type = ProviderType.YOUTUBE
    override val label = "YouTube Music"
    override val capabilities = setOf(
        ProviderCapability.SEARCH,
        ProviderCapability.BROWSE,
        ProviderCapability.PLAYLIST_IMPORT,
        ProviderCapability.EXTERNAL_PLAYBACK,
        ProviderCapability.STREAM_PLAYBACK,
        ProviderCapability.LYRICS
    )

    override suspend fun search(query: String): Result<ProviderPage> =
        repository.search(query).map { page ->
            ProviderPage(
                items = page.allItems.mapNotNull { repository.toTrack(it) }
                    .distinctBy { it.id }
            )
        }

    override suspend fun browse(remoteId: String): Result<ProviderPage> =
        repository.browse(remoteId).map { page ->
            ProviderPage(
                items = page.tracks.mapNotNull { repository.toTrack(it) }
                    .distinctBy { it.id }
            )
        }

    override suspend fun importPlaylist(remoteId: String): Result<Long> {
        val browseId = when {
            remoteId.startsWith("VL") -> remoteId
            remoteId.length == 34 && remoteId.startsWith("OLAK5uy_") -> remoteId
            else -> "VL$remoteId"
        }
        return repository.importPlaylist(
            YtItem(type = YtItemType.PLAYLIST, title = "YouTube Music playlist", browseId = browseId)
        )
    }
}
