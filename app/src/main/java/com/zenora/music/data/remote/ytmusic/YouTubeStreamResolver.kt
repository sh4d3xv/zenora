/*
 * ZENORA — GPL-3.0
 * Resolves YouTube Music catalogue tracks into short-lived audio URLs.
 *
 * The primary path is NewPipeExtractor v0.27.x. Tests on this build host showed
 * that googlevideo serves only the first ~1.1 MB of a video for URLs minted by
 * a bare InnerTube `player` call (no valid `n` parameter): the opening range is
 * 206, then every later range is 403, so playback dies about a minute in. The
 * current extractor performs YouTube's cipher / throttling work and returns a
 * URL that serves the whole track (verified byte-for-byte, 4.6 MB in one
 * continuous read). That is why the extractor is now the first attempt.
 *
 * The direct InnerTube path is kept as the fallback. It answers in ~300 ms
 * instead of 1–3 s, so it is still the better answer for the rare video the
 * extractor refuses. URLs and headers are never persisted: only the video id is
 * stored, and a fresh, signed URL is fetched whenever the queue opens a track.
 */
package com.zenora.music.data.remote.ytmusic

import android.net.Uri
import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NewPipeRequest
import org.schabi.newpipe.extractor.downloader.Response as NewPipeResponse
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.stream.StreamInfo

/**
 * One playable audio URL plus the headers its media fetch must carry. Search
 * results and the queue only ever keep the video id; this object lives for the
 * lifetime of a playback attempt and is never persisted.
 */
data class ResolvedAudioStream(
    val url: String,
    val headers: Map<String, String>,
    val mimeType: String,
    val bitrate: Int,
    val clientName: String,
    val expiresAt: Long
)

@Singleton
class YouTubeStreamResolver @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val gson: Gson
) {

    private val lock = Any()
    private val newPipeLock = Any()
    private val newPipeReady = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Video ids already being warmed, so a prefetch is never queued twice. */
    private val prefetching = mutableSetOf<String>()

    private val cache = object : LinkedHashMap<String, CacheEntry>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean =
            size > MAX_ENTRIES
    }

    /** Backwards-compatible convenience used by the data source factory. */
    fun resolve(videoId: String): String? = resolveStream(videoId)?.url

    fun resolveStream(videoId: String, maxBitrate: Int = Int.MAX_VALUE): ResolvedAudioStream? {
        if (videoId.isBlank()) return null
        val key = "$maxBitrate:$videoId"
        val now = System.currentTimeMillis()
        synchronized(lock) {
            cache[key]?.let { cached ->
                if (cached.expiresAt > now) return cached.stream
            }
        }

        // NewPipeExtractor first: it applies YouTube's cipher and throttling
        // deobfuscation, so its URL serves the whole track.
        val resolved = runCatching { resolveWithNewPipe(videoId, maxBitrate) }
            .onFailure { Log.w(TAG, "NewPipe resolve failed for $videoId: ${it.message}") }
            .getOrNull()
            ?: runCatching { resolveWithInnerTube(videoId, maxBitrate) }
                .onFailure { Log.w(TAG, "InnerTube resolve failed for $videoId: ${it.message}") }
                .getOrNull()

        store(key, resolved)
        if (resolved != null) {
            Log.i(
                TAG,
                "Resolved $videoId via ${resolved.clientName} " +
                    "${resolved.bitrate / 1000} kbps ${resolved.mimeType.substringBefore(';')}"
            )
        }
        return resolved
    }

    /**
     * Warms the next tracks of a queue while the current one plays. Resolving
     * takes one to three seconds, so paying it during playback makes skips feel
     * instant; the work is bounded and every call is deduplicated.
     */
    fun prefetch(videoIds: List<String>, maxBitrate: Int = Int.MAX_VALUE) {
        val now = System.currentTimeMillis()
        val targets = synchronized(lock) {
            videoIds
                .filter { it.isNotBlank() }
                .filter { id ->
                    val cached = cache["$maxBitrate:$id"]
                    cached == null || cached.expiresAt <= now || cached.stream == null
                }
                .filter { prefetching.add("$maxBitrate:$it") }
                .distinct()
                .take(PREFETCH_LIMIT)
        }
        if (targets.isEmpty()) return
        scope.launch {
            for (id in targets) {
                runCatching { resolveStream(id, maxBitrate) }
                synchronized(lock) { prefetching.remove("$maxBitrate:$id") }
            }
        }
    }

    private fun store(videoId: String, resolved: ResolvedAudioStream?) {
        // Failures are not cached: a prefetch that lost a bot-check race must
        // never make the listener's own play attempt fail instantly.
        if (resolved == null) return
        val ttl = (resolved.expiresAt - System.currentTimeMillis()).coerceIn(
            MIN_SUCCESS_TTL_MS,
            MAX_SUCCESS_TTL_MS
        )
        synchronized(lock) {
            cache[videoId] = CacheEntry(resolved, System.currentTimeMillis() + ttl)
        }
    }

    // --------------------------------------------------------------- NewPipe

    private fun resolveWithNewPipe(videoId: String, maxBitrate: Int): ResolvedAudioStream? {
        ensureNewPipe()
        // NewPipeExtractor keeps shared caches and a JavaScript interpreter;
        // resolve one video at a time so a background prefetch can never race
        // the track the listener just asked for.
        val info = synchronized(newPipeLock) {
            StreamInfo.getInfo(WATCH_URL + videoId)
        }
        val streams = info.audioStreams.filter { !it.url.isNullOrBlank() }
        if (streams.isEmpty()) return null

        // Prefer AAC in MP4: every Android decoder handles it, and the format
        // survives seeking without the container quirks of a bare WebM track.
        val aac = streams.filter { it.getFormat()?.mimeType.orEmpty().startsWith("audio/mp4") }
        val pool = aac.ifEmpty { streams }
        val target = AudioQualityCeiling.select(pool.map { it.averageBitrate }, maxBitrate)
        val best = pool
            .filter { it.averageBitrate == target }
            .minByOrNull { it.averageBitrate }
            ?: pool.minByOrNull { it.averageBitrate }
            ?: return null
        val url = best.url ?: return null
        val client = clientFromUrl(url) ?: VISIONOS_CLIENT
        return ResolvedAudioStream(
            url = url,
            headers = client.mediaHeaders(),
            mimeType = best.getFormat()?.mimeType.orEmpty(),
            bitrate = best.averageBitrate,
            clientName = "NewPipe/${client.name}",
            expiresAt = expiryFromUrl(url)
        )
    }

    private fun ensureNewPipe() {
        if (newPipeReady.get()) return
        synchronized(lock) {
            if (newPipeReady.get()) return
            NewPipe.init(OkHttpDownloader(okHttpClient))
            newPipeReady.set(true)
        }
    }

    /** NewPipe's HTTP bridge, so its traffic shares ZENORA's OkHttp stack. */
    private class OkHttpDownloader(
        private val client: OkHttpClient
    ) : Downloader() {

        override fun execute(request: NewPipeRequest): NewPipeResponse {
            val method = request.httpMethod().uppercase(Locale.ROOT)
            val payload = request.dataToSend()
            val body = when {
                payload != null -> payload.toRequestBody()
                method == "POST" || method == "PUT" || method == "PATCH" ->
                    ByteArray(0).toRequestBody()
                else -> null
            }
            val builder = okhttp3.Request.Builder()
                .url(request.url())
                .method(method, body)
            request.headers().forEach { (name, values) ->
                values.forEach { value -> builder.addHeader(name, value) }
            }
            if (request.headers().keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                builder.header("User-Agent", CHROME_USER_AGENT)
            }
            return try {
                client.newCall(builder.build()).execute().use { response ->
                    NewPipeResponse(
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

    // ------------------------------------------------------------- InnerTube

    private fun resolveWithInnerTube(videoId: String, maxBitrate: Int): ResolvedAudioStream? {
        for (client in CLIENTS) {
            val body = JsonObject().apply {
                add("context", JsonObject().apply {
                    add("client", client.toJson())
                    add("user", JsonObject().apply { addProperty("lockedSafetyMode", false) })
                })
                addProperty("videoId", videoId)
                addProperty("contentCheckOk", true)
                addProperty("racyCheckOk", true)
            }
            val request = Request.Builder()
                .url(PLAYER_URL)
                .header("Content-Type", "application/json")
                .header("Origin", client.origin)
                .header("Referer", "${client.origin}/")
                .header("User-Agent", client.userAgent)
                .post(gson.toJson(body).toRequestBody(JSON_MEDIA_TYPE))
                .build()

            val root = try {
                okHttpClient.newCall(request).execute().use { response ->
                    val text = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code}")
                    }
                    JsonParser.parseString(text).takeIf { it.isJsonObject }?.asJsonObject
                        ?: throw IOException("Unexpected player payload")
                }
            } catch (error: Exception) {
                Log.d(TAG, "${client.name} request failed: ${error.message}")
                continue
            }

            val playability = root.getAsJsonObject("playabilityStatus")
            val status = playability?.stringOrNull("status")
            if (status != "OK") {
                val reason = playability?.stringOrNull("reason")
                Log.d(TAG, "${client.name} says $status ($reason)")
                continue
            }

            return parseStream(root, client, maxBitrate)
        }
        return null
    }

    private fun parseStream(
        root: JsonObject,
        client: InnerTubeClient,
        maxBitrate: Int
    ): ResolvedAudioStream? {
        val streamingData = root.getAsJsonObject("streamingData") ?: return null
        val candidates = mutableListOf<JsonObject>()
        streamingData.getAsJsonArray("adaptiveFormats")?.forEach { element ->
            element.takeIf { it.isJsonObject }?.asJsonObject?.let(candidates::add)
        }
        streamingData.getAsJsonArray("formats")?.forEach { element ->
            element.takeIf { it.isJsonObject }?.asJsonObject?.let(candidates::add)
        }

        val audio = candidates.filter { format ->
            val mime = format.stringOrNull("mimeType").orEmpty()
            mime.startsWith("audio/") && !format.stringOrNull("url").isNullOrBlank()
        }
        if (audio.isEmpty()) return null

        val aac = audio.filter {
            it.stringOrNull("mimeType").orEmpty().startsWith("audio/mp4")
        }
        val pool = aac.ifEmpty { audio }
        val target = AudioQualityCeiling.select(
            pool.mapNotNull { it.intOrNull("bitrate") },
            maxBitrate
        )
        val chosen = pool.firstOrNull { it.intOrNull("bitrate") == target }
            ?: pool.minByOrNull { it.intOrNull("bitrate") ?: Int.MAX_VALUE }
            ?: return null

        val url = chosen.stringOrNull("url") ?: return null
        val bitrate = chosen.intOrNull("bitrate") ?: 0
        val mime = chosen.stringOrNull("mimeType").orEmpty()
        return ResolvedAudioStream(
            url = url,
            headers = client.mediaHeaders(),
            mimeType = mime,
            bitrate = bitrate,
            clientName = client.name,
            expiresAt = expiryFromUrl(url)
        )
    }

    // ---------------------------------------------------------------- helpers

    private fun JsonObject.stringOrNull(key: String): String? =
        get(key)?.takeUnless { it.isJsonNull }?.asString

    private fun JsonObject.intOrNull(key: String): Int? =
        get(key)?.takeUnless { it.isJsonNull }?.asInt

    private fun expiryFromUrl(url: String): Long {
        val expire = runCatching {
            Uri.parse(url).getQueryParameter("expire")?.toLongOrNull()
        }.getOrNull()
        return if (expire != null && expire > 0L) {
            expire * 1000L - EXPIRY_SAFETY_MS
        } else {
            System.currentTimeMillis() + MAX_SUCCESS_TTL_MS
        }
    }

    private fun clientFromUrl(url: String): InnerTubeClient? {
        val name = runCatching {
            Uri.parse(url).getQueryParameter("c")?.uppercase(Locale.ROOT)
        }.getOrNull() ?: return null
        return when {
            name.startsWith("VISIONOS") -> VISIONOS_CLIENT
            name.startsWith("IOS") -> iosClient
            name == "ANDROID_VR" -> ANDROID_VR_CLIENT
            name.startsWith("ANDROID") -> ANDROID_CLIENT
            name.startsWith("TVHTML5") -> TVHTML5_CLIENT
            name.startsWith("WEB") || name == "MWEB" -> WEB_CLIENT
            else -> null
        }
    }

    private data class CacheEntry(val stream: ResolvedAudioStream?, val expiresAt: Long)

    private data class InnerTubeClient(
        val name: String,
        val clientName: String,
        val clientVersion: String,
        val deviceMake: String? = null,
        val deviceModel: String? = null,
        val osName: String? = null,
        val osVersion: String? = null,
        val androidSdkVersion: Int? = null,
        val userAgent: String,
        val origin: String
    ) {
        fun toJson(): JsonObject = JsonObject().apply {
            addProperty("clientName", clientName)
            addProperty("clientVersion", clientVersion)
            addProperty("hl", "en")
            addProperty("gl", "US")
            deviceMake?.let { addProperty("deviceMake", it) }
            deviceModel?.let { addProperty("deviceModel", it) }
            osName?.let { addProperty("osName", it) }
            osVersion?.let { addProperty("osVersion", it) }
            androidSdkVersion?.let { addProperty("androidSdkVersion", it) }
        }

        fun mediaHeaders(): Map<String, String> = buildMap {
            put("User-Agent", userAgent)
            put("Origin", origin)
            put("Referer", "$origin/")
            put("Accept", "*/*")
        }
    }

    private companion object {
        const val TAG = "ZenoraYT"
        const val PLAYER_URL = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false"
        const val WATCH_URL = "https://www.youtube.com/watch?v="
        const val MIN_SUCCESS_TTL_MS = 60_000L
        const val MAX_SUCCESS_TTL_MS = 20 * 60_000L
        const val EXPIRY_SAFETY_MS = 90_000L
        const val MAX_ENTRIES = 48
        const val PREFETCH_LIMIT = 2

        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        const val CHROME_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

        /** iOS is the fast InnerTube fallback: it answers with a plain audio URL. */
        val iosClient = InnerTubeClient(
            name = "IOS",
            clientName = "IOS",
            clientVersion = "20.10.4",
            deviceMake = "Apple",
            deviceModel = "iPhone16,2",
            osName = "iPhone",
            osVersion = "18.3.2.22D82",
            userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            origin = "https://www.youtube.com"
        )

        /**
         * The extractor mints its media URLs as visionOS, so the fetch has to
         * wear the same identity. The agent comes from the extractor itself so
         * the two cannot drift apart.
         */
        val VISIONOS_CLIENT: InnerTubeClient
            get() = InnerTubeClient(
                name = "VISIONOS",
                clientName = "VISIONOS",
                clientVersion = "1.02",
                deviceMake = "Apple",
                deviceModel = "RealityDevice14,1",
                osName = "visionOS",
                osVersion = "1.2.21O232",
                userAgent = runCatching {
                    YoutubeParsingHelper.getVisionOsUserAgent(NewPipe.getPreferredLocalization())
                }.getOrElse {
                    "com.google.visionos.youtube/1.02 (RealityDevice14,1; U; CPU visionOS 1_2 " +
                        "like Mac OS X; en-US) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148"
                },
                origin = "https://www.youtube.com"
            )

        val ANDROID_VR_CLIENT = InnerTubeClient(
            name = "ANDROID_VR",
            clientName = "ANDROID_VR",
            clientVersion = "1.62.27",
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            osName = "Android",
            osVersion = "12",
            androidSdkVersion = 32,
            userAgent = "com.google.android.apps.youtube.vr.oculus/1.62.27 " +
                "(Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1) gzip",
            origin = "https://www.youtube.com"
        )

        val ANDROID_CLIENT = InnerTubeClient(
            name = "ANDROID",
            clientName = "ANDROID",
            clientVersion = "20.10.38",
            deviceMake = "Google",
            deviceModel = "Pixel 9 Pro",
            osName = "Android",
            osVersion = "15",
            androidSdkVersion = 35,
            userAgent = "com.google.android.youtube/20.10.38 " +
                "(Linux; U; Android 15; en_US; Pixel 9 Pro; Build/AP4A.250205.002) gzip",
            origin = "https://www.youtube.com"
        )

        val TVHTML5_CLIENT = InnerTubeClient(
            name = "TVHTML5",
            clientName = "TVHTML5",
            clientVersion = "7.20250101.00.00",
            userAgent = "Mozilla/5.0(SMART-TV; Linux; Tizen 4.0.0.2) AppleWebkit/605.1.15 " +
                "(KHTML, like Gecko) SamsungBrowser/9.2 TV Safari/605.1.15",
            origin = "https://www.youtube.com"
        )

        val WEB_CLIENT = InnerTubeClient(
            name = "WEB",
            clientName = "WEB",
            clientVersion = "2.20250101.00.00",
            userAgent = CHROME_USER_AGENT,
            origin = "https://www.youtube.com"
        )

        /** InnerTube fallbacks, fastest and most reliable first. */
        val CLIENTS = listOf(iosClient, ANDROID_CLIENT)
    }
}
