/*
 * ZENORA — GPL-3.0
 * Adapted from BitChord's KuGou.kt (GPL-3.0, commit a085ac6f) and Metrolist's
 * KuGouLyricsProvider. See NOTICE.md for the change log.
 */
package com.zenora.music.data.provider

import com.google.gson.JsonParser
import com.zenora.music.data.lyrics.LyricsDocument
import com.zenora.music.data.lyrics.LyricsUnavailable
import com.zenora.music.data.lyrics.LrcParser
import java.io.IOException
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Line-synced lyrics from KuGou's public mobile catalogue.
 *
 * Three unauthenticated calls are chained: search the song to get its audio
 * fingerprint (`hash`), search lyric candidates against that hash, then
 * download the winning candidate. A keyword-only search is kept as a fallback
 * for tracks the fingerprint lookup misses.
 */
@Singleton
class KuGouLyricsProvider @Inject constructor(
    private val okHttpClient: OkHttpClient
) : LyricsProvider {

    override val id = "kugou"
    override val label = "KuGou"
    override val official = false

    override suspend fun fetch(query: LyricsQuery): LyricsDocument? {
        val track = query.track
        if (track.title.isBlank()) return null
        val keyword = keyword(track.title, track.artist, track.album)
        val seconds = (track.durationMs / 1_000).toInt()

        val candidate = withContext(Dispatchers.IO) {
            searchSongs(keyword, seconds)?.firstNotNullOfOrNull { hash -> searchLyrics(hash = hash) }
                ?: searchLyrics(keyword = keyword, seconds = seconds)
        } ?: return null

        val raw = withContext(Dispatchers.IO) { download(candidate.first, candidate.second) }
            ?: return null
        val cleaned = raw.stripCredits()
        if (cleaned.isBlank() || cleaned.isInstrumentalNotice()) return null

        val document = LrcParser.parse(
            trackKey = track.id,
            raw = cleaned,
            provider = id,
            sourceLabel = label
        )
        return document.takeIf { it.lines.isNotEmpty() || it.plainLyrics.isNotBlank() }
    }

    private fun searchSongs(keyword: String, seconds: Int): List<String>? {
        val url = "https://mobileservice.kugou.com/api/v3/search/song".toHttpUrl().newBuilder()
            .addQueryParameter("version", "9108")
            .addQueryParameter("plat", "0")
            .addQueryParameter("pagesize", "8")
            .addQueryParameter("showtype", "0")
            .addQueryParameter("keyword", keyword)
            .build()
        val body = get(url.toString()) ?: return null
        val root = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() ?: return null
        val info = root.getAsJsonObject("data")?.getAsJsonArray("info") ?: return null
        return info.mapNotNull { element ->
            val row = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val hash = row.string("hash") ?: return@mapNotNull null
            val duration = row.int("duration") ?: -1
            hash to duration
        }
            .filter { (_, duration) -> seconds <= 0 || duration <= 0 || abs(duration - seconds) <= DURATION_TOLERANCE_SECONDS }
            .sortedBy { (_, duration) -> if (duration <= 0) Int.MAX_VALUE else abs(duration - seconds) }
            .map { it.first }
    }

    private fun searchLyrics(hash: String? = null, keyword: String? = null, seconds: Int = -1): Pair<String, String>? {
        val builder = "https://lyrics.kugou.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("ver", "1")
            .addQueryParameter("man", "yes")
            .addQueryParameter("client", "pc")
        when {
            hash != null -> builder.addQueryParameter("hash", hash)
            keyword != null -> {
                builder.addQueryParameter("keyword", keyword)
                if (seconds > 0) builder.addQueryParameter("duration", (seconds * 1_000).toString())
            }
            else -> return null
        }
        val body = get(builder.build().toString()) ?: return null
        val root = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() ?: return null
        val candidates = root.getAsJsonArray("candidates") ?: return null
        return candidates.firstOrNull { it.isJsonObject }?.asJsonObject?.let { row ->
            val candidateId = row.string("id") ?: return@let null
            val accessKey = row.string("accesskey") ?: return@let null
            candidateId to accessKey
        }
    }

    private fun download(id: String, accessKey: String): String? {
        val url = "https://lyrics.kugou.com/download".toHttpUrl().newBuilder()
            .addQueryParameter("fmt", "lrc")
            .addQueryParameter("charset", "utf8")
            .addQueryParameter("client", "pc")
            .addQueryParameter("ver", "1")
            .addQueryParameter("id", id)
            .addQueryParameter("accesskey", accessKey)
            .build()
        val body = get(url.toString()) ?: return null
        val root = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() ?: return null
        val content = root.string("content") ?: return null
        return runCatching {
            Base64.getDecoder().decode(content).toString(Charsets.UTF_8)
        }.getOrNull()
    }

    private fun get(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        return try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                response.body?.string()
            }
        } catch (error: IOException) {
            throw LyricsUnavailable("KuGou lyrics are unreachable right now.", error)
        }
    }

    private fun keyword(title: String, artist: String, album: String?): String = buildString {
        append(title.stripParenthetical())
        append(" - ")
        append(artist.stripParenthetical())
        if (!album.isNullOrBlank()) {
            append(' ')
            append(album)
        }
    }

    private fun String.stripParenthetical(): String =
        replace(Regex("""[(（].*?[)）]"""), "").trim().ifBlank { this }

    /**
     * KuGou's files open and close with uncredited songwriter/composer lines
     * that carry real timestamps. Cut from either end up to the first/last
     * "label: value" line, limited to the first and last 30 lines.
     */
    internal fun String.stripCredits(): String {
        val lines = lineSequence().filter { STAMPED.matches(it) }.toList()
        if (lines.isEmpty()) return ""
        val headLimit = min(30, lines.lastIndex)
        val headCut = (headLimit downTo 0).firstOrNull { CREDIT.matches(lines[it]) }?.let { it + 1 } ?: 0
        val body = lines.drop(headCut)
        if (body.isEmpty()) return ""
        val tailLimit = min(30, body.lastIndex)
        val tailCut = (0..tailLimit).firstOrNull { CREDIT.matches(body[body.lastIndex - it]) }?.let { it + 1 } ?: 0
        return body.dropLast(tailCut).joinToString("\n")
    }

    internal fun String.isInstrumentalNotice(): Boolean {
        val lines = lineSequence().map { it.replace(STAMP, "").trim() }.filter { it.isNotEmpty() }.toList()
        return lines.isNotEmpty() && lines.all { INSTRUMENTAL.containsMatchIn(it) }
    }

    private fun com.google.gson.JsonObject.string(name: String): String? =
        get(name)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }

    private fun com.google.gson.JsonObject.int(name: String): Int? =
        get(name)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asInt }.getOrNull() }

    private companion object {
        const val DURATION_TOLERANCE_SECONDS = 8
        const val USER_AGENT = "ZENORA/1.4 (Android; +https://github.com/sh4d3xv/zenora)"
        val STAMP = Regex("""\[\d{2}:\d{2}\.\d{2,3}]""")
        val INSTRUMENTAL = Regex("""纯音乐.*欣赏""")
        val STAMPED = Regex("""\[\d{2}:\d{2}\.\d{2,3}].*""")
        val CREDIT = Regex(""".+][^\[]+[:：].+""")
    }
}
