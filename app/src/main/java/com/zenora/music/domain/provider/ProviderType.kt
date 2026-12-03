package com.zenora.music.domain.provider

import com.zenora.music.domain.model.TrackSource

/**
 * Canonical music provider identity. Kept separate from [TrackSource] so the
 * database can store the exact upstream provider while the UI keeps using the
 * small source enum it already renders.
 */
enum class ProviderType {
    LOCAL,
    SPOTIFY,
    YOUTUBE;

    val trackSource: TrackSource
        get() = when (this) {
            LOCAL -> TrackSource.LOCAL
            SPOTIFY -> TrackSource.SPOTIFY
            YOUTUBE -> TrackSource.YOUTUBE
        }

    companion object {
        fun fromSource(source: TrackSource): ProviderType = when (source) {
            TrackSource.LOCAL -> LOCAL
            TrackSource.SPOTIFY -> SPOTIFY
            TrackSource.YOUTUBE -> YOUTUBE
        }

        fun fromId(raw: String?): ProviderType? =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }

        /** Recovers the provider from the legacy prefixed track id. */
        fun fromTrackId(id: String): ProviderType = when {
            id.startsWith("spotify:") -> SPOTIFY
            id.startsWith("youtube:") -> YOUTUBE
            else -> LOCAL
        }

        /** Upstream id embedded in the legacy prefixed track id. */
        fun upstreamId(id: String): String? = when {
            id.startsWith("spotify:") -> id.removePrefix("spotify:").ifBlank { null }
            id.startsWith("youtube:") -> id.removePrefix("youtube:").ifBlank { null }
            id.startsWith("local:") -> id.removePrefix("local:").ifBlank { null }
            else -> null
        }
    }
}

/** Features a provider actually implements. */
enum class ProviderCapability {
    SEARCH,
    BROWSE,
    PLAYLIST_IMPORT,
    ACCOUNT,
    LOCAL_PLAYBACK,
    EXTERNAL_PLAYBACK,
    STREAM_PLAYBACK,
    LYRICS
}
