package com.zenora.music.data.scrobble

import com.google.gson.JsonParser
import com.zenora.music.data.remote.IntegrationConfig
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

data class LastFmSession(val sessionKey: String, val username: String)

class LastFmException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Last.fm official API client (api.audioscrobbler.com 2.0).
 *
 * Application key/secret are owner-level (BuildConfig from local.properties),
 * never user-typed and never sent to the backend. The user authorises through
 * Last.fm's own web page; only the resulting session key is stored, encrypted.
 */
@Singleton
class LastFmClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val config: IntegrationConfig
) {

    fun isConfigured(): Boolean = config.isLastFmConfigured

    suspend fun getToken(): String = call("auth.getToken", emptyMap())
        .get("token")?.asString
        ?: throw LastFmException("Last.fm did not return a token.")

    suspend fun getSession(token: String): LastFmSession {
        val session = call("auth.getSession", mapOf("token" to token))
            .getAsJsonObject("session")
            ?: throw LastFmException("Last.fm did not return a session.")
        return LastFmSession(
            sessionKey = session.get("key")?.asString
                ?: throw LastFmException("Last.fm session key is missing."),
            username = session.get("name")?.asString.orEmpty()
        )
    }

    suspend fun updateNowPlaying(sessionKey: String, artist: String, title: String, album: String?, durationMs: Long) {
        val params = mutableMapOf(
            "method" to "track.updateNowPlaying",
            "artist" to artist,
            "track" to title,
            "sk" to sessionKey
        )
        album?.takeIf { it.isNotBlank() }?.let { params["album"] = it }
        if (durationMs > 0) params["duration"] = (durationMs / 1000L).toString()
        call(params)
    }

    suspend fun scrobble(
        sessionKey: String,
        artist: String,
        title: String,
        album: String?,
        durationMs: Long,
        playedAtSeconds: Long
    ) {
        val params = mutableMapOf(
            "method" to "track.scrobble",
            "artist" to artist,
            "track" to title,
            "timestamp" to playedAtSeconds.toString(),
            "sk" to sessionKey
        )
        album?.takeIf { it.isNotBlank() }?.let { params["album"] = it }
        if (durationMs > 0) params["duration"] = (durationMs / 1000L).toString()
        call(params)
    }

    private suspend fun call(method: String, extra: Map<String, String>) =
        call(extra + ("method" to method))

    private suspend fun call(params: Map<String, String>): com.google.gson.JsonObject =
        withContext(Dispatchers.IO) {
            if (!isConfigured()) {
                throw LastFmException(
                    "Last.fm is not configured in this build (missing API key/secret)."
                )
            }
            // Last.fm signs every parameter except api_sig, format and callback.
            val signed = params + mapOf("api_key" to config.lastFmApiKey)
            val body = FormBody.Builder()
            signed.toSortedMap().forEach { (key, value) -> body.add(key, value) }
            body.add("format", "json")
            body.add("api_sig", signature(signed, config.lastFmSecret))

            val request = Request.Builder()
                .url(API_URL)
                .post(body.build())
                .header("User-Agent", USER_AGENT)
                .build()

            try {
                okHttpClient.newCall(request).execute().use { response ->
                    val payload = response.body?.string().orEmpty()
                    val root = runCatching { JsonParser.parseString(payload) }
                        .getOrNull()
                    if (!response.isSuccessful || root == null || !root.isJsonObject) {
                        throw LastFmException("Last.fm rejected the request (${response.code}).")
                    }
                    val json = root.asJsonObject
                    json.get("error")?.takeIf { it.isJsonPrimitive }?.let { error ->
                        val message = json.get("message")?.asString ?: "unknown error"
                        throw LastFmException("Last.fm error ${error.asInt}: $message")
                    }
                    json
                }
            } catch (error: LastFmException) {
                throw error
            } catch (error: IOException) {
                throw LastFmException("Last.fm is unreachable right now.", error)
            }
        }

    companion object {
        const val API_URL = "https://ws.audioscrobbler.com/2.0/"
        private const val USER_AGENT = "ZENORA/1.2 (Android)"

        /**
         * Last.fm signature: sort every parameter by key, concatenate
         * `key + value`, append the shared secret and MD5 the result.
         * `api_sig` and `format` are excluded by the caller.
         */
        fun signature(params: Map<String, String>, secret: String): String {
            val joined = params.toSortedMap()
                .entries
                .joinToString("") { (key, value) -> key + value }
            val digest = MessageDigest.getInstance("MD5")
                .digest((joined + secret).toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
