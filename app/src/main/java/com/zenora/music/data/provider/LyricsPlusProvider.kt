/*
 * ZENORA — GPL-3.0
 * Adapted from BitChord's LyricsPlus.kt (GPL-3.0, commit a085ac6f). See
 * NOTICE.md for the change log.
 */
package com.zenora.music.data.provider

import com.google.gson.JsonParser
import com.zenora.music.data.lyrics.LyricLine
import com.zenora.music.data.lyrics.LyricWord
import com.zenora.music.data.lyrics.LyricsDocument
import com.zenora.music.data.lyrics.LyricsUnavailable
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Syllable-timed lyrics from LyricsPlus, the open backend behind YouLy+.
 *
 * It aggregates Apple Music, QQ Music and Musixmatch and exposes Apple's own
 * syllable splits. Hosting is volunteer mirrors that come and go, so every
 * mirror is asked at once and the first real answer wins; the winner is
 * remembered for the next track.
 */
@Singleton
class LyricsPlusProvider @Inject constructor(
    private val okHttpClient: OkHttpClient
) : LyricsProvider {

    override val id = "lyricsplus"
    override val label = "LyricsPlus"
    override val official = false

    private val lastGood = AtomicReference<String?>(null)

    override suspend fun fetch(query: LyricsQuery): LyricsDocument? = coroutineScope {
        val track = query.track
        if (track.title.isBlank()) return@coroutineScope null
        val hosts = lastGood.get()
            ?.let { listOf(it) + MIRRORS.filterNot { mirror -> mirror == it } }
            ?: MIRRORS
        val pending = hosts.map { host ->
            host to async(Dispatchers.IO) { fetchHost(host, query) }
        }.toMutableList()

        try {
            while (pending.isNotEmpty()) {
                val (host, document) = select {
                    pending.forEach { (host, job) -> job.onAwait { host to it } }
                }
                pending.removeAll { it.first == host }
                if (document != null) {
                    lastGood.set(host)
                    return@coroutineScope document
                }
            }
            null
        } finally {
            pending.forEach { it.second.cancel() }
        }
    }

    private fun fetchHost(host: String, query: LyricsQuery): LyricsDocument? {
        val track = query.track
        val url = "$host/v2/lyrics/get".toHttpUrl().newBuilder()
            .addQueryParameter("title", track.title)
            .addQueryParameter("artist", track.artist)
            .apply {
                val seconds = track.durationMs / 1_000
                if (seconds > 0) addQueryParameter("duration", seconds.toString())
                if (!track.album.isNullOrBlank()) addQueryParameter("album", track.album)
            }
            .build()
        val body = download(url.toString()) ?: return null
        val root = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() ?: return null
        val rows = root.getAsJsonArray("lyrics") ?: return null
        val lines = rows.mapNotNull { element ->
            val row = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val start = row.long("time") ?: return@mapNotNull null
            val duration = row.long("duration") ?: 0L
            val words = mergeSyllables(row.getAsJsonArray("syllabus"))
            val text = words.joinToString(" ") { it.text }
                .ifBlank { row.string("text")?.trim().orEmpty() }
            if (text.isBlank()) return@mapNotNull null
            LyricLine(
                text = text,
                startMs = start,
                endMs = if (duration > 0) start + duration else 0L,
                words = words
            )
        }.sortedBy { it.startMs }
        if (lines.isEmpty()) return null
        val timed = lines.mapIndexed { index, line ->
            line.copy(endMs = line.endMs.takeIf { it > line.startMs } ?: lines.getOrNull(index + 1)?.startMs ?: 0L)
        }
        return LyricsDocument(
            trackKey = track.id,
            provider = id,
            lines = timed,
            plainLyrics = timed.joinToString("\n") { it.text },
            instrumental = timed.all { it.text.isBlank() || it.text == "♪" },
            sourceLabel = label,
            format = if (timed.any { it.hasWordTiming }) "enhanced_lrc" else "lrc"
        )
    }

    /**
     * Glues syllables back into words. The API's own spacing is the word
     * boundary — a trailing space is the only thing saying two syllables are
     * one word. Each word keeps its first start and last end for the sweep.
     */
    internal fun mergeSyllables(array: com.google.gson.JsonArray?): List<LyricWord> {
        if (array == null) return emptyList()
        val words = mutableListOf<LyricWord>()
        val buffer = StringBuilder()
        var start = -1L
        var end = -1L
        var trailingSpace = false

        fun flush() {
            if (buffer.isNotBlank() && start >= 0) {
                words += LyricWord(
                    text = buffer.toString().trim(),
                    startMs = start,
                    endMs = end.coerceAtLeast(start),
                    hasTrailingSpace = trailingSpace
                )
            }
            buffer.clear()
            start = -1L
            end = -1L
            trailingSpace = false
        }

        array.forEach { element ->
            val row = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val text = row.string("text") ?: return@forEach
            val time = row.long("time") ?: return@forEach
            val duration = row.long("duration") ?: 0L
            if (start < 0) start = time
            end = time + duration
            buffer.append(text)
            if (text.endsWith(' ')) {
                trailingSpace = true
                flush()
            }
        }
        flush()
        return words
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
            // A dead mirror is expected; the other hosts are still racing.
            null
        }
    }

    private fun com.google.gson.JsonObject.string(name: String): String? =
        get(name)?.takeIf { it.isJsonPrimitive }?.asString

    private fun com.google.gson.JsonObject.long(name: String): Long? =
        get(name)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asLong }.getOrNull() }

    private companion object {
        const val MAX_RESPONSE_CHARS = 1_048_576
        const val USER_AGENT = "ZENORA/1.4 (Android; +https://github.com/sh4d3xv/zenora)"
        val MIRRORS = listOf(
            "https://lyricsplus.prjktla.my.id",
            "https://lyricsplus.atomix.one",
            "https://lyricsplus.binimum.org",
            "https://lyricsplus.prjktla.workers.dev",
            "https://lyricsplus-seven.vercel.app",
            "https://lyrics-plus-backend.vercel.app"
        )
    }
}
