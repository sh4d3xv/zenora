package com.zenora.music.data.lyrics

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.zenora.music.data.local.dao.LyricsDao
import com.zenora.music.data.local.entity.LyricsCacheEntity
import com.zenora.music.data.provider.LyricsProviderRegistry
import com.zenora.music.data.provider.ProviderAttempt
import com.zenora.music.data.remote.ytmusic.YtMusicException
import com.zenora.music.domain.model.Track
import com.zenora.music.domain.model.TrackSource
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Resolves lyrics for a track:
 *
 *  1. Room cache (instant, offline, keeps the user's sync offset).
 *  2. The provider chain (YouTube Music, LRCLIB, SimpMusic, BetterLyrics,
 *     lyrics.ovh) with timeouts, fallback and request deduplication.
 *
 * Nothing is invented or scraped; an empty chain result becomes an explicit
 * unavailable state with the provider attempts attached.
 */
@Singleton
class LyricsRepository @Inject constructor(
    private val lyricsDao: LyricsDao,
    private val registry: LyricsProviderRegistry,
    private val gson: Gson
) {

    suspend fun load(track: Track, refresh: Boolean = false): LyricsResult {
        val key = track.id
        val cached = lyricsDao.get(key)
        if (!refresh && cached != null) {
            return LyricsResult.Ready(cached.toDocument())
        }

        val videoId = resolveVideoId(track)
        val outcome = registry.resolve(track, videoId)
        val document = outcome.document
            ?: return LyricsResult.Unavailable(outcome.failureReason, outcome.attempts)

        val persisted = persistDocument(document)
        return LyricsResult.Ready(persisted)
    }

    suspend fun setOffset(trackKey: String, offsetMs: Long) {
        lyricsDao.updateOffset(trackKey, offsetMs)
    }

    suspend fun clear(trackKey: String) = lyricsDao.delete(trackKey)

    suspend fun prune(cutoff: Long) = lyricsDao.deleteOlderThan(cutoff)

    // ------------------------------------------------------------- internals

    private fun resolveVideoId(track: Track): String? = when {
        track.source == TrackSource.YOUTUBE -> track.id.removePrefix("youtube:")
        track.externalUrl?.contains("music.youtube.com/watch") == true ->
            Regex("""[?&]v=([A-Za-z0-9_-]{6,})""")
                .find(track.externalUrl)
                ?.groupValues?.getOrNull(1)
        else -> null
    }

    private suspend fun persistDocument(document: LyricsDocument): LyricsDocument {
        val existing = lyricsDao.get(document.trackKey)
        val existingOffset = existing?.offsetMs ?: 0L
        val merged = document.copy(offsetMs = existingOffset)
        lyricsDao.upsert(
            LyricsCacheEntity(
                trackKey = merged.trackKey,
                provider = merged.provider,
                syncedLyrics = if (merged.lines.isEmpty()) null else
                    merged.lines.joinToString("\n") { "[${it.startMs}] ${it.text}" },
                plainLyrics = merged.plainLyrics,
                instrumental = merged.instrumental,
                sourceLabel = merged.sourceLabel,
                offsetMs = merged.offsetMs,
                fetchedAt = System.currentTimeMillis(),
                wordsJson = encodeWords(merged),
                // Keep a previously cached translation/romanization when the
                // lyric text itself is unchanged; otherwise drop it.
                translationJson = existing?.translationJson?.takeIf {
                    existing.provider == merged.provider
                },
                romanizationJson = existing?.romanizationJson?.takeIf {
                    existing.provider == merged.provider
                },
                language = merged.language ?: existing?.language,
                translationLanguage = existing?.translationLanguage,
                translationProvider = existing?.translationProvider,
                translatedAt = existing?.translatedAt,
                format = merged.format,
                expiresAt = 0L
            )
        )
        return merged
    }

    private fun encodeWords(document: LyricsDocument): String? {
        if (!document.hasWordTiming) return null
        val rows = document.lines.map { line ->
            line.words.map { word ->
                WordJson(text = word.text, start = word.startMs, end = word.endMs)
            }
        }
        return gson.toJson(rows)
    }

    private fun decodeWords(json: String?): List<List<LyricWord>> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val type = object : TypeToken<List<List<WordJson>>>() {}.type
            gson.fromJson<List<List<WordJson>>>(json, type).orEmpty()
                .map { row ->
                    row.map { LyricWord(it.text, it.start, it.end) }
                }
        }.getOrDefault(emptyList())
    }

    private fun LyricsCacheEntity.toDocument(): LyricsDocument {
        val parsed = syncedLyrics
            ?.lineSequence()
            ?.mapNotNull { raw ->
                val match = Regex("""^\[(\d+)]\s?(.*)$""").find(raw.trim())
                    ?: return@mapNotNull null
                LyricLine(match.groupValues[2], match.groupValues[1].toLongOrNull() ?: 0L)
            }
            ?.toList()
            .orEmpty()
        val words = decodeWords(wordsJson)
        val lines = parsed.mapIndexed { index, line ->
            line.copy(
                endMs = parsed.getOrNull(index + 1)?.startMs ?: line.endMs,
                words = words.getOrNull(index).orEmpty()
            )
        }
        return LyricsDocument(
            trackKey = trackKey,
            provider = provider,
            lines = lines,
            plainLyrics = plainLyrics.orEmpty(),
            instrumental = instrumental,
            sourceLabel = sourceLabel,
            offsetMs = offsetMs,
            format = format ?: "lrc",
            language = language,
            translationLanguage = translationLanguage
        )
    }

    private data class WordJson(val text: String, val start: Long, val end: Long)
}
