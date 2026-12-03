package com.zenora.music.data.provider

import com.zenora.music.data.lyrics.LyricsDocument
import com.zenora.music.domain.model.Track

/**
 * One lyric source. Providers are deliberately tiny: resolve a query and
 * return a document, or null when the source has nothing for that song.
 *
 * They never throw for "not found"; unexpected network errors are allowed to
 * bubble so the registry can record which provider failed and keep going.
 */
interface LyricsProvider {
    /** Stable id used in caches and diagnostics. */
    val id: String

    /** Human label shown in the UI. */
    val label: String

    /** True for official/licensed sources, false for community/unofficial. */
    val official: Boolean

    suspend fun fetch(query: LyricsQuery): LyricsDocument?
}

data class LyricsQuery(
    val track: Track,
    val videoId: String?
)

data class ProviderAttempt(
    val providerId: String,
    val providerLabel: String,
    val success: Boolean,
    val error: String? = null
)

data class ProviderOutcome(
    val document: LyricsDocument?,
    val attempts: List<ProviderAttempt>
) {
    val failureReason: String
        get() {
            if (attempts.isEmpty()) return "No lyric providers are enabled."
            val networkFailures = attempts.count { it.error != null }
            return when {
                networkFailures == attempts.size ->
                    "Lyric providers are unreachable. Check your connection and retry."
                else -> "No synchronized lyrics found for this track."
            }
        }
}
