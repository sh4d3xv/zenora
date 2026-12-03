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

/**
 * lyrics.ovh — free, key-less plain-lyrics API. Used only as the last resort
 * when no synchronized source has the song, so the UI can still show words
 * (clearly labelled as unsynchronized).
 */
@Singleton
class LyricsOvhClient @Inject constructor(
    private val okHttpClient: OkHttpClient
) {

    suspend fun fetch(artist: String, title: String): String? = withContext(Dispatchers.IO) {
        if (artist.isBlank() || title.isBlank()) return@withContext null
        val url = "https://api.lyrics.ovh/v1".toHttpUrl().newBuilder()
            .addPathSegment(artist.trim())
            .addPathSegment(title.trim())
            .build()

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val root = runCatching {
                    JsonParser.parseString(response.body?.string().orEmpty())
                }.getOrNull() ?: return@withContext null
                if (!root.isJsonObject) return@withContext null
                root.asJsonObject.get("lyrics")
                    ?.takeIf { it.isJsonPrimitive }
                    ?.asString
                    ?.replace("\r\n", "\n")
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
            }
        } catch (error: IOException) {
            throw LyricsUnavailable("Lyrics service is unreachable right now.", error)
        }
    }

    private companion object {
        const val USER_AGENT = "ZENORA/1.2 (Android; +https://github.com/ak0ng/zenora)"
    }
}
