package com.zenora.music.domain.provider

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single lookup point for provider adapters. Injection order is irrelevant;
 * the registry is keyed by [ProviderType].
 */
@Singleton
class ProviderRegistry @Inject constructor(
    providers: Set<@JvmSuppressWildcards MusicProvider>
) {
    private val byType: Map<ProviderType, MusicProvider> =
        providers.associateBy { it.type }

    fun get(type: ProviderType): MusicProvider? = byType[type]

    fun require(type: ProviderType): MusicProvider =
        byType[type] ?: error("No MusicProvider registered for $type")

    fun all(): List<MusicProvider> = byType.values.toList()
}
