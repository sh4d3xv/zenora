package com.zenora.music.domain.provider

import com.zenora.music.data.repository.MusicRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * Adapter over the existing local library repository. Local files remain the
 * only provider that can play audio inside ZENORA.
 */
@Singleton
class LocalMusicProvider @Inject constructor(
    private val musicRepository: MusicRepository
) : MusicProvider {

    override val type = ProviderType.LOCAL
    override val label = "On this device"
    override val capabilities = setOf(
        ProviderCapability.SEARCH,
        ProviderCapability.LOCAL_PLAYBACK,
        ProviderCapability.LYRICS
    )

    override suspend fun search(query: String): Result<ProviderPage> = runCatching {
        ProviderPage(items = musicRepository.search(query).first())
    }
}
