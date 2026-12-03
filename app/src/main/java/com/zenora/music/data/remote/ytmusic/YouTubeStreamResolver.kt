/*
 * ZENORA — GPL-3.0
 * Uses NewPipeExtractor (GPL-3.0) to turn a YouTube video id into a temporary
 * audio stream URL. This file is the only place that touches the extractor.
 */
package com.zenora.music.data.remote.ytmusic

import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.stream.StreamInfo

/**
 * Resolves playable audio URLs for YouTube Music catalogue tracks.
 *
 * Results are cached briefly because the URLs are signed and expire. Every
 * failure returns `null` and is cached for a short negative window, so a
 * blocked video cannot hammer the extractor on each retry.
 */
@Singleton
class YouTubeStreamResolver @Inject constructor(
    private val okHttpClient: OkHttpClient
) {

    private val lock = Any()
    private var initialized = false

    private val cache = object : LinkedHashMap<String, Entry>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean =
            size > MAX_ENTRIES
    }

    fun resolve(videoId: String): String? {
        if (videoId.isBlank()) return null
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val cached = cache[videoId]
            if (cached != null && cached.expiresAt > now) return cached.url
        }

        val url = runCatching { extract(videoId) }.getOrNull()
        synchronized(lock) {
            cache[videoId] = Entry(
                url = url,
                expiresAt = now + if (url != null) URL_TTL_MS else FAILURE_TTL_MS
            )
        }
        return url
    }

    private fun extract(videoId: String): String? {
        ensureInitialized()
        val info = StreamInfo.getInfo(WATCH_URL + videoId)
        val streams = info.audioStreams.filter { stream ->
            !stream.url.isNullOrBlank() && stream.averageBitrate > 0
        }
        if (streams.isEmpty()) return null
        // Prefer a stream close to 128 kbps: enough for music, small buffers.
        val best = streams.minByOrNull { abs(it.averageBitrate - TARGET_BITRATE) }
            ?: return null
        return best.url
    }

    private fun ensureInitialized() {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            NewPipe.init(OkHttpDownloader(okHttpClient))
            initialized = true
        }
    }

    private data class Entry(val url: String?, val expiresAt: Long)

    /** NewPipe's HTTP bridge. Kept minimal: one call, one response. */
    private class OkHttpDownloader(
        private val client: OkHttpClient
    ) : Downloader() {

        override fun execute(request: Request): Response {
            val method = request.httpMethod().uppercase()
            val payload = request.dataToSend()
            val body = when {
                payload != null -> payload.toRequestBody()
                method == "POST" || method == "PUT" || method == "PATCH" -> ByteArray(0).toRequestBody()
                else -> null
            }
            val builder = okhttp3.Request.Builder()
                .url(request.url())
                .method(method, body)
            request.headers().forEach { (name, values) ->
                values.forEach { value -> builder.addHeader(name, value) }
            }
            return try {
                client.newCall(builder.build()).execute().use { response ->
                    Response(
                        response.code,
                        response.message,
                        response.headers.toMultimap(),
                        response.body?.string().orEmpty(),
                        response.request.url.toString()
                    )
                }
            } catch (error: IOException) {
                throw error
            }
        }
    }

    private companion object {
        const val WATCH_URL = "https://www.youtube.com/watch?v="
        const val TARGET_BITRATE = 128_000
        const val URL_TTL_MS = 30 * 60 * 1000L
        const val FAILURE_TTL_MS = 60 * 1000L
        const val MAX_ENTRIES = 40
    }
}
