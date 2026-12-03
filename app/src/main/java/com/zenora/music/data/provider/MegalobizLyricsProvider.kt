/*
 * ZENORA — GPL-3.0
 * Adapted from BitChord's Megalobiz.kt (GPL-3.0, commit a085ac6f). See
 * NOTICE.md for the change log.
 */
package com.zenora.music.data.provider

import com.zenora.music.data.lyrics.LyricsDocument
import com.zenora.music.data.lyrics.LyricsUnavailable
import com.zenora.music.data.lyrics.LrcParser
import com.zenora.music.data.lyrics.format.EnhancedLrcParser
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Line-synced community LRC from Megalobiz. The site has no API: the search
 * result links to a download page whose lyric block is embedded as HTML, so
 * this is a deliberately small, defensive scrape of one documented shape.
 */
@Singleton
class MegalobizLyricsProvider @Inject constructor(
    private val okHttpClient: OkHttpClient
) : LyricsProvider {

    override val id = "megalobiz"
    override val label = "Megalobiz"
    override val official = false

    override suspend fun fetch(query: LyricsQuery): LyricsDocument? {
        val track = query.track
        if (track.title.isBlank()) return null
        val raw = withContext(Dispatchers.IO) { scrape(track.title, track.artist) } ?: return null
        val document = LrcParser.parse(track.id, raw, id, label)
        return document.takeIf { it.lines.any { line -> line.text.isNotBlank() } }
    }

    private fun scrape(title: String, artist: String): String? {
        val search = "$BASE/searchall".toHttpUrl().newBuilder()
            .addQueryParameter("qry", "$artist $title".trim())
            .build()
        val results = download(search.toString()) ?: return null
        val path = LRC_LINK.find(results)?.groupValues?.getOrNull(1) ?: return null
        val page = download(BASE + path.replace("&amp;", "&")) ?: return null
        val body = LRC_BODY.find(page)?.groupValues?.getOrNull(1) ?: return null
        return body
            .replace(Regex("""(?i)<br\s*/?>"""), "\n")
            .replace(Regex("""<[^>]+>"""), "")
            .let(EnhancedLrcParser::decodeEntities)
            .trim()
            .takeIf { it.isNotBlank() }
    }

    private fun download(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml")
            .get()
            .build()
        return try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                response.body?.string()?.takeIf { it.length <= MAX_RESPONSE_CHARS }
            }
        } catch (error: IOException) {
            throw LyricsUnavailable("Megalobiz is unreachable right now.", error)
        }
    }

    private companion object {
        const val BASE = "https://www.megalobiz.com"
        const val MAX_RESPONSE_CHARS = 2_097_152
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 ZENORA/1.4"
        val LRC_LINK = Regex("""href=["'](/lrc/maker/download/[^"']+)["']""", RegexOption.IGNORE_CASE)
        val LRC_BODY = Regex(
            """id=["']lrc_[^"']*_details["'][^>]*>(.*?)</span>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
    }
}
