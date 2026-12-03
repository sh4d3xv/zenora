/*
 * ZENORA — GPL-3.0
 * Adapted from BitChord's SimpMusicLyrics (GPL-3.0, commit a085ac6f) and
 * Metrolist's SimpMusic provider. See NOTICE.md for the change log.
 */
package com.zenora.music.data.provider

import com.google.gson.JsonParser
import com.zenora.music.data.lyrics.LyricsDocument
import com.zenora.music.data.lyrics.LyricsUnavailable
import com.zenora.music.data.lyrics.LrcParser
import com.zenora.music.data.lyrics.format.EnhancedLrcParser
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Community lyric database from SimpMusic, keyed on the exact YouTube video id.
 *
 * The video id is what makes this source valuable: title/artist lookups can
 * return a different edit of the same song and drift out of sync, while this
 * one asks for the track that is actually playing. Rich sync (word timing) is
 * preferred, then plain synchronized LRC.
 *
 * The host geoblocks some regions with `403 Access denied from your region`;
 * that is reported as "no lyrics" so the chain continues.
 */
@Singleton
class SimpMusicLyricsProvider @Inject constructor(
    private val okHttpClient: OkHttpClient
) : LyricsProvider {

    override val id = "simpmusic"
    override val label = "SimpMusic"
    override val official = false

    override suspend fun fetch(query: LyricsQuery): LyricsDocument? {
        val videoId = query.videoId?.takeIf { it.isNotBlank() } ?: return null
        val payload = withContext(Dispatchers.IO) { download(videoId) } ?: return null
        val root = runCatching { JsonParser.parseString(payload) }.getOrNull()
            ?.takeIf { it.isJsonObject }
            ?.asJsonObject
            ?: return null
        if (root.get("success")?.asBoolean != true) return null

        val durationSeconds = (query.track.durationMs / 1_000).toInt()
        val track = root.getAsJsonArray("data")
            ?.mapNotNull { it.takeIf { element -> element.isJsonObject }?.asJsonObject }
            ?.filter { row ->
                val duration = row.get("duration")?.takeIf { it.isJsonPrimitive }?.asInt ?: 0
                durationSeconds <= 0 || duration <= 0 || abs(duration - durationSeconds) <= DURATION_TOLERANCE_SECONDS
            }
            ?.minByOrNull { row ->
                val duration = row.get("duration")?.takeIf { it.isJsonPrimitive }?.asInt ?: 0
                if (duration <= 0) Int.MAX_VALUE else abs(duration - durationSeconds)
            }
            ?: return null

        track.stringField("richSyncLyrics")?.let { rich ->
            val document = EnhancedLrcParser.parse(
                trackKey = query.track.id,
                raw = rich,
                provider = id,
                sourceLabel = label
            )
            if (document.lines.isNotEmpty()) return document
        }

        track.stringField("syncedLyrics")?.let { synced ->
            val document = LrcParser.parse(
                trackKey = query.track.id,
                raw = synced,
                provider = id,
                sourceLabel = label
            )
            if (document.lines.isNotEmpty()) return document
        }

        val plain = track.stringField("plainLyrics") ?: return null
        return LyricsDocument(
            trackKey = query.track.id,
            provider = id,
            lines = emptyList(),
            plainLyrics = plain,
            instrumental = false,
            sourceLabel = label,
            format = "plain"
        )
    }

    private fun download(videoId: String): String? {
        val request = Request.Builder()
            .url(BASE + videoId)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        return try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                // Region blocks answer 403 with HTML; never feed that to the parser.
                body.takeIf { it.trimStart().startsWith("{") }
            }
        } catch (error: IOException) {
            throw LyricsUnavailable("SimpMusic lyrics are unreachable right now.", error)
        }
    }

    private fun com.google.gson.JsonObject.stringField(name: String): String? =
        get(name)
            ?.takeIf { it.isJsonPrimitive }
            ?.asString
            ?.takeIf { it.isNotBlank() }

    private companion object {
        const val BASE = "https://api-lyrics.simpmusic.org/v1/"
        const val DURATION_TOLERANCE_SECONDS = 10
        const val USER_AGENT = "ZENORA/1.3 (Android; +https://github.com/sh4d3xv/zenora)"
    }
}
