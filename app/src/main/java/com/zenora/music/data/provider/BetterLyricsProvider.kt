/*
 * ZENORA — GPL-3.0
 * Adapted from BitChord's BetterLyrics.kt (GPL-3.0, commit a085ac6f) and
 * Metrolist's BetterLyricsProvider. See NOTICE.md for the change log.
 */
package com.zenora.music.data.provider

import com.google.gson.JsonParser
import com.zenora.music.data.lyrics.LyricsDocument
import com.zenora.music.data.lyrics.LyricsUnavailable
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
 * BetterLyrics serves Apple Music style TTML — per-syllable timings and often
 * translations — from one key-less lookup by title, artist and duration.
 *
 * Only the original host is used: the project's newer API sits behind a
 * browser challenge that a native client cannot solve, so it is not worth
 * pretending to support.
 */
@Singleton
class BetterLyricsProvider @Inject constructor(
    private val okHttpClient: OkHttpClient
) : LyricsProvider {

    override val id = "betterlyrics"
    override val label = "BetterLyrics"
    override val official = false

    override suspend fun fetch(query: LyricsQuery): LyricsDocument? {
        val track = query.track
        if (track.title.isBlank()) return null

        val urls = buildList {
            if (!track.album.isNullOrBlank()) add(url(track, withAlbum = true))
            add(url(track, withAlbum = false))
        }

        for (url in urls) {
            val ttml = withContext(Dispatchers.IO) { download(url) } ?: continue
            if (!TtmlParser.looksLikeTtml(ttml)) continue
            val document = TtmlParser.parse(
                trackKey = track.id,
                raw = ttml,
                provider = id,
                sourceLabel = label
            )
            if (document.lines.isNotEmpty()) return document
        }
        return null
    }

    private fun url(track: com.zenora.music.domain.model.Track, withAlbum: Boolean): String =
        BASE.toHttpUrl().newBuilder()
            .addQueryParameter("s", track.title)
            .addQueryParameter("a", track.artist)
            .apply {
                val seconds = track.durationMs / 1_000
                if (seconds > 0) addQueryParameter("d", seconds.toString())
                if (withAlbum) addQueryParameter("al", track.album?.trim().orEmpty())
            }
            .build()
            .toString()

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
                val body = response.body?.string().orEmpty()
                if (body.length > MAX_RESPONSE_CHARS) return@use null
                runCatching {
                    JsonParser.parseString(body)
                        .takeIf { it.isJsonObject }
                        ?.asJsonObject
                        ?.get("ttml")
                        ?.takeIf { it.isJsonPrimitive }
                        ?.asString
                }.getOrNull()
            }
        } catch (error: IOException) {
            throw LyricsUnavailable("BetterLyrics is unreachable right now.", error)
        }
    }

    private companion object {
        const val BASE = "https://lyrics-api.boidu.dev/getLyrics"
        const val MAX_RESPONSE_CHARS = 1_048_576
        const val USER_AGENT = "ZENORA/1.3 (Android; +https://github.com/sh4d3xv/zenora)"
    }
}
