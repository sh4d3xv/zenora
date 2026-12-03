package com.zenora.music.data.lyrics

import com.google.gson.JsonParser
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

data class LrcLibTrack(
    val id: Long,
    val trackName: String,
    val artistName: String,
    val albumName: String,
    val durationSeconds: Double,
    val instrumental: Boolean,
    val plainLyrics: String?,
    val syncedLyrics: String?
)

/**
 * LRCLIB client. LRCLIB is a free, open, key-less community lyrics database
 * that explicitly serves synchronized (LRC) lyrics. Only its public API is
 * used; nothing is scraped.
 */
@Singleton
class LrcLibClient @Inject constructor(
    private val okHttpClient: OkHttpClient
) {

    suspend fun search(trackName: String, artistName: String): List<LrcLibTrack> =
        withContext(Dispatchers.IO) {
            val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                .addQueryParameter("track_name", trackName)
                .addQueryParameter("artist_name", artistName)
                .build()

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .get()
                .build()

            try {
                okHttpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) return@withContext emptyList()
                    val root = runCatching { JsonParser.parseString(body) }.getOrNull()
                    if (root == null || !root.isJsonArray) return@withContext emptyList()
                    root.asJsonArray.mapNotNull { element ->
                        val o = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                        LrcLibTrack(
                            id = o.get("id")?.asLong ?: 0L,
                            trackName = o.get("trackName")?.asString.orEmpty(),
                            artistName = o.get("artistName")?.asString.orEmpty(),
                            albumName = o.get("albumName")?.asString.orEmpty(),
                            durationSeconds = o.get("duration")?.asDouble ?: 0.0,
                            instrumental = o.get("instrumental")?.asBoolean ?: false,
                            plainLyrics = o.get("plainLyrics")?.takeIf { it.isJsonPrimitive }?.asString,
                            syncedLyrics = o.get("syncedLyrics")?.takeIf { it.isJsonPrimitive }?.asString
                        )
                    }
                }
            } catch (error: IOException) {
                throw LyricsUnavailable("Lyrics service is unreachable right now.", error)
            }
        }

    private companion object {
        const val USER_AGENT = "ZENORA/1.1 (Android; +https://github.com/ak0ng/zenora)"
    }
}

class LyricsUnavailable(message: String, cause: Throwable? = null) : Exception(message, cause)
