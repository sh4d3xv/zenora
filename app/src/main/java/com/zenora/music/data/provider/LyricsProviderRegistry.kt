package com.zenora.music.data.provider

import com.zenora.music.domain.model.Track
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Ordered lyric provider chain with per-provider timeouts and request
 * deduplication.
 *
 * Ordering, best timing first:
 *
 *  - Video-keyed lookups (SimpMusic) come first when the track maps to a
 *    YouTube id, because they cannot return a different edit of the song.
 *  - BetterLyrics then supplies Apple Music TTML with per-syllable timing.
 *  - YouTube Music's own timed lyrics, LRCLIB synced LRC, and finally
 *    lyrics.ovh plain text.
 *
 * A provider failure never aborts the chain. The returned [ProviderOutcome]
 * records every attempt so the UI can explain what happened.
 */
@Singleton
class LyricsProviderRegistry @Inject constructor(
    private val simpMusic: SimpMusicLyricsProvider,
    private val betterLyrics: BetterLyricsProvider,
    private val ytMusic: YtMusicLyricsProvider,
    private val lrclib: LrclibLyricsProvider,
    private val lyricsOvh: LyricsOvhProvider
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val inFlight = mutableMapOf<String, Deferred<ProviderOutcome>>()

    private val timeoutMs = 12_000L

    suspend fun resolve(track: Track, videoId: String?): ProviderOutcome {
        val key = "${track.id}|$videoId"
        val deferred = mutex.withLock {
            inFlight[key] ?: scope.async {
                runChain(track, videoId)
            }.also { inFlight[key] = it }
        }
        return try {
            deferred.await()
        } finally {
            mutex.withLock { inFlight.remove(key) }
        }
    }

    private suspend fun runChain(track: Track, videoId: String?): ProviderOutcome {
        val order = buildList {
            if (!videoId.isNullOrBlank()) add(simpMusic)
            add(betterLyrics)
            add(ytMusic)
            add(lrclib)
            add(lyricsOvh)
        }
        val attempts = mutableListOf<ProviderAttempt>()
        for (provider in order) {
            val query = LyricsQuery(track, videoId)
            try {
                val document = withTimeoutOrNull(timeoutMs) { provider.fetch(query) }
                if (document != null) {
                    attempts += ProviderAttempt(provider.id, provider.label, success = true)
                    return ProviderOutcome(document, attempts)
                }
                attempts += ProviderAttempt(provider.id, provider.label, success = false)
            } catch (error: Exception) {
                attempts += ProviderAttempt(
                    providerId = provider.id,
                    providerLabel = provider.label,
                    success = false,
                    error = error.message ?: "unavailable"
                )
            }
        }
        return ProviderOutcome(document = null, attempts = attempts)
    }
}
