package com.zenora.music.data.remote.ytmusic

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Client for YouTube Music's public web/internal endpoints.
 *
 * Public catalogue reads (search, browse, charts, lyrics) do not require a
 * Google account or an owner-issued API key. The key below is the fixed public
 * web-player identifier that ships inside music.youtube.com itself; it is not
 * a secret and not the owner's Data API key.
 *
 * This is an unofficial provider. It is isolated behind this class so it can
 * be replaced by an official API implementation without touching the UI.
 */
@Singleton
class YtMusicClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val gson: Gson,
    private val catalogCacheDao: com.zenora.music.data.local.dao.CatalogCacheDao,
    private val tokenStore: com.zenora.music.data.auth.TokenStore
) {

    private val clientVersion: String by lazy {
        val stamp = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
        "1.$stamp.01.00"
    }

    suspend fun search(query: String, limit: Int = 20): YtSearchPage = withContext(Dispatchers.IO) {
        val body = baseBody().apply {
            addProperty("query", query)
            addProperty("params", SEARCH_SONGS_AND_MORE)
        }
        val root = post("search", body)
        val page = YtMusicParser.parseSearch(root)
        page.copy(
            sections = page.sections.map { section ->
                section.copy(items = section.items.take(limit))
            }
        )
    }

    suspend fun browse(browseId: String): YtBrowsePage = withContext(Dispatchers.IO) {
        val body = baseBody().apply { addProperty("browseId", browseId) }
        YtMusicParser.parseBrowse(post("browse", body))
    }

    suspend fun charts(): YtBrowsePage = browse("FEmusic_charts")

    /** Editorial home shelves (mixes, moods, new releases) without an API key. */
    suspend fun home(): YtBrowsePage = browse("FEmusic_home")

    /** Mood and genre entry points used by the Discover screen. */
    suspend fun moodsAndGenres(): YtBrowsePage = browse("FEmusic_moods_and_genres")

    /**
     * Resolve synced lyrics for a video id: the `next` endpoint exposes the
     * lyrics browse id, and the Android Music client renders timed lines.
     */
    suspend fun lyrics(videoId: String): YtLyrics? = withContext(Dispatchers.IO) {
        val nextBody = baseBody().apply { addProperty("videoId", videoId) }
        val nextRoot = post("next", nextBody)
        val browseId = Regex("""MPLYt[A-Za-z0-9_-]{5,}""")
            .find(nextRoot.toString())
            ?.value
            ?: return@withContext null

        val mobileBody = mobileBody().apply { addProperty("browseId", browseId) }
        val lyricsRoot = post("browse", mobileBody)
        YtMusicParser.parseLyrics(lyricsRoot)
    }

    // ------------------------------------------------------------------ http

    private fun baseBody(): JsonObject = JsonObject().apply {
        add("context", JsonObject().apply {
            add("client", JsonObject().apply {
                addProperty("clientName", "WEB_REMIX")
                addProperty("clientVersion", clientVersion)
                addProperty("hl", "en")
                addProperty("gl", "US")
            })
            add("user", JsonObject())
        })
    }

    private fun mobileBody(): JsonObject = JsonObject().apply {
        add("context", JsonObject().apply {
            add("client", JsonObject().apply {
                addProperty("clientName", "ANDROID_MUSIC")
                addProperty("clientVersion", "7.27.52")
                addProperty("androidSdkVersion", 33)
                addProperty("osName", "Android")
                addProperty("osVersion", "13")
                addProperty("hl", "en")
                addProperty("gl", "US")
            })
            add("user", JsonObject())
        })
    }

    private suspend fun post(
        endpoint: String,
        body: JsonObject,
        cacheable: Boolean = true,
        cookieOverride: String? = null,
        authUserOverride: String? = null,
        visitorOverride: String? = null
    ): JsonObject {
        val payload = gson.toJson(body)
        val accountTag = if (cookieOverride != null) "probe" else tokenStore.youtubeAccountTag()
        val cacheKey = "yt:$accountTag:$endpoint:${payload.hashCode()}"
        val ttlMs = when (endpoint) {
            "search" -> 10 * 60_000L
            "next" -> 60 * 60_000L
            else -> 30 * 60_000L
        }
        if (cacheable) {
            val cached = runCatching {
                catalogCacheDao.get(cacheKey, System.currentTimeMillis())
            }.getOrNull()
            if (cached != null) {
                runCatching { JsonParser.parseString(cached.payload) }
                    .getOrNull()
                    ?.takeIf { it.isJsonObject }
                    ?.let { return it.asJsonObject }
            }
        }

        val session = tokenStore.readYouTubeSession()
        val cookie = cookieOverride ?: session?.cookie
        val authUser = authUserOverride ?: session?.authUser
        val visitor = visitorOverride ?: session?.visitorData

        val builder = Request.Builder()
            .url("$BASE_URL/$endpoint?alt=json&key=$PUBLIC_WEB_KEY")
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))

        if (!cookie.isNullOrBlank()) {
            builder.header("Cookie", cookie)
            com.zenora.music.data.auth.YouTubeAuthHeaders
                .authorization(cookie)
                ?.let { builder.header("Authorization", it) }
            builder.header("X-Goog-AuthUser", authUser ?: "0")
            if (!visitor.isNullOrBlank()) builder.header("X-Goog-Visitor-Id", visitor)
        }

        val request = builder.build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw YtMusicException(
                        "YouTube Music responded ${response.code}",
                        IOException(text.take(200))
                    )
                }
                val element = JsonParser.parseString(text)
                if (!element.isJsonObject) {
                    throw YtMusicException("YouTube Music returned an unexpected payload")
                }
                if (cacheable) {
                    runCatching {
                        catalogCacheDao.put(
                            com.zenora.music.data.local.entity.CatalogCacheEntity(
                                key = cacheKey,
                                payload = text,
                                fetchedAt = System.currentTimeMillis(),
                                expiresAt = System.currentTimeMillis() + ttlMs
                            )
                        )
                    }
                }
                return element.asJsonObject
            }
        } catch (error: YtMusicException) {
            throw error
        } catch (error: IOException) {
            throw YtMusicException("YouTube Music is unreachable right now", error)
        }
    }

    /**
     * Asks YouTube who the given cookie belongs to. Used straight after the
     * in-app sign-in so "connected" is never claimed for a rejected cookie.
     */
    suspend fun accountFor(
        cookie: String,
        authUser: String = "0",
        visitorData: String? = null
    ): com.zenora.music.data.auth.YouTubeAccountInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val root = post(
                endpoint = "account/account_menu",
                body = baseBody(),
                cacheable = false,
                cookieOverride = cookie,
                authUserOverride = authUser,
                visitorOverride = visitorData
            )
            com.zenora.music.data.auth.YouTubeAccountParser.parse(root)
        }.getOrNull()
    }

    private companion object {
        const val BASE_URL = "https://music.youtube.com/youtubei/v1"
        const val PUBLIC_WEB_KEY = "AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX30"
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:88.0) Gecko/20100101 Firefox/88.0"

        // Filter: songs + videos + albums + artists + playlists.
        const val SEARCH_SONGS_AND_MORE = "EgWKAQIIAWoKEAkQBRAKEAMQBA%3D%3D"
    }
}
