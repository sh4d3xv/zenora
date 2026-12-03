package com.zenora.music.domain.provider

import com.zenora.music.domain.model.Track

/** One page of provider results. Providers that cannot page leave the token null. */
data class ProviderPage(
    val items: List<Track>,
    val nextPageToken: String? = null
)

/**
 * Uniform contract over the existing per-source repositories.
 *
 * Implementations are thin adapters: they never own a second HTTP client or a
 * second playback engine, they only expose the repository logic the app
 * already has through one shape. That keeps the provider split real without
 * duplicating code.
 */
interface MusicProvider {
    val type: ProviderType
    val label: String
    val capabilities: Set<ProviderCapability>

    /** True when the provider can be used right now (configured/connected). */
    fun isAvailable(): Boolean = true

    suspend fun search(query: String): Result<ProviderPage> =
        Result.failure(UnsupportedOperationException("$label does not support search"))

    suspend fun browse(remoteId: String): Result<ProviderPage> =
        Result.failure(UnsupportedOperationException("$label does not support browsing"))

    /** Imports a playlist by its upstream id and returns the local playlist row. */
    suspend fun importPlaylist(remoteId: String): Result<Long> =
        Result.failure(UnsupportedOperationException("$label does not support playlist import"))
}
