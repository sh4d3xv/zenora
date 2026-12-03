/*
 * ZENORA — GPL-3.0
 * Adapted from BitChord's Unison.kt (GPL-3.0, commit a085ac6f). See NOTICE.md
 * for the change log.
 */
package com.zenora.music.data.provider

import com.google.gson.JsonParser
import com.zenora.music.data.lyrics.LyricLine
import com.zenora.music.data.lyrics.LyricsDocument
import com.zenora.music.data.lyrics.LyricsUnavailable
import com.zenora.music.data.lyrics.LrcParser
import com.zenora.music.data.lyrics.format.TtmlParser
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Community-submitted lyrics. Coverage is thin and uneven, which is why it
 * sits low in the chain, but it occasionally carries a track none of the
 * licensed catalogues do. Three shapes come back: Apple TTML, stamped LRC or
 * plain text, and the payload says which.
 */
@Singleton
class UnisonLyricsProvider @Inject constructor(
    private val okHttpClient: OkHttpClient
) : LyricsProvider {

    override val id = "unison"
    override val label = "Unison"
    override val official = false

    override suspend fun fetch(query: LyricsQuery): LyricsDocument? {
        val track = query.track
        if (track.title.isBlank()) return null
        val url = BASE.toHttpUrl().newBuilder()
            .addQueryParameter("song", track.title)
            .addQueryParameter("artist", track.artist)
            .apply {
                if (!track.album.isNullOrBlank()) addQueryParameter("album", track.album)
                val seconds = track.durationMs / 1_000
                if (seconds > 0) addQueryParameter("duration", seconds.toString())
            }
            .build()
        val body = withContext(Dispatchers.IO) { download(url.toString()) } ?: return null
        val root = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() ?: return null
        if (root.get("success")?.takeIf { it.isJsonPrimitive }?.asBoolean != true) return null
        val data = root.getAsJsonObject("data") ?: return null
        val text = data.string("lyrics")?.takeIf { it.isNotBlank() } ?: return null
        val format = data.string("format").orEmpty()
        val syncType = data.string("syncType").orEmpty()

        val document = when {
            format.equals("ttml", ignoreCase = true) && TtmlParser.looksLikeTtml(text) ->
                TtmlParser.parse(track.id, text, id, label)
            syncType.equals("plain", ignoreCase = true) -> plainDocument(track.id, text)
            else -> LrcParser.parse(track.id, text, id, label)
        }
        return document.takeIf { it.lines.isNotEmpty() || it.plainLyrics.isNotBlank() }
    }

    private fun plainDocument(trackKey: String, text: String): LyricsDocument {
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }
            .map { LyricLine(text = it, startMs = 0L) }
            .toList()
        return LyricsDocument(
            trackKey = trackKey,
            provider = id,
            lines = lines,
            plainLyrics = text.trim(),
            instrumental = lines.isEmpty(),
            sourceLabel = label,
            format = "plain"
        )
    }

    private fun download(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        return try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                response.body?.string()?.takeIf { it.length <= MAX_RESPONSE_CHARS }
            }
        } catch (error: IOException) {
            throw LyricsUnavailable("Unison is unreachable right now.", error)
        }
    }

    private fun com.google.gson.JsonObject.string(name: String): String? =
        get(name)?.takeIf { it.isJsonPrimitive }?.asString

    private companion object {
        const val BASE = "https://unison.boidu.dev/lyrics"
        const val MAX_RESPONSE_CHARS = 1_048_576
        const val USER_AGENT = "ZENORA/1.4 (Android; +https://github.com/sh4d3xv/zenora)"
    }
}
