package com.zenora.music.data.scrobble

import com.google.gson.JsonParser
import com.zenora.music.data.remote.IntegrationConfig
import com.zenora.music.data.remote.zenora.ZenoraBackendClient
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

/** Where a pending web authorisation should send the user. */
data class LastFmAuthStart(val token: String, val url: String)

class LastFmException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Last.fm official API client (api.audioscrobbler.com 2.0).
 *
 * Two deployment shapes are supported and share this class:
 *
 *  - **Direct**: the build carries its own API key/secret (`ZENORA_LASTFM_*`)
 *    and signs every call locally.
 *  - **Backend proxy**: only the optional ZENORA backend knows the shared
 *    secret; the app forwards plain fields and the user's session key.
 *
 * Either way the user authorises through Last.fm's own web page, and only the
 * resulting session key is stored, encrypted.
 */
@Singleton
class LastFmClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val config: IntegrationConfig,
    private val backend: ZenoraBackendClient
) {

    /** True when this build can sign Last.fm calls itself. */
    fun isDirectConfigured(): Boolean = config.isLastFmDirectConfigured

    fun isConfigured(): Boolean =
        config.isLastFmDirectConfigured || config.isBackendConfigured

    /** Starts the web authorisation flow and returns the token and URL. */
    suspend fun beginAuth(callback: String): LastFmAuthStart {
        if (config.isLastFmDirectConfigured) {
            val token = getToken()
            val url = "https://www.last.fm/api/auth/?" +
                "api_key=${config.lastFmApiKey}" +
                "&cb=${java.net.URLEncoder.encode(callback, "UTF-8")}"
            return LastFmAuthStart(token, url)
        }
        val start = backend.beginLastFmAuth(callback).getOrElse { error ->
            throw LastFmException(error.message ?: "The backend could not start Last.fm sign-in.", error)
        }
        return LastFmAuthStart(start.token, start.url)
    }

    suspend fun getToken(): String = call("auth.getToken", emptyMap())
        .get("token")?.asString
        ?: throw LastFmException("Last.fm did not return a token.")

    suspend fun getSession(token: String): LastFmSession {
        if (!config.isLastFmDirectConfigured) {
            val session = backend.completeLastFmAuth(token).getOrElse { error ->
                throw LastFmException(
                    error.message ?: "The backend could not complete Last.fm sign-in.",
                    error
                )
            }
            return LastFmSession(session.sessionKey, session.username)
        }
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
        if (!config.isLastFmDirectConfigured) {
            backend.lastFmNowPlaying(sessionKey, artist, title, album, durationMs)
                .getOrElse { throw LastFmException(it.message ?: "Last.fm rejected the update.", it) }
            return
        }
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
        if (!config.isLastFmDirectConfigured) {
            backend.lastFmScrobble(sessionKey, artist, title, album, durationMs, playedAtSeconds)
                .getOrElse { throw LastFmException(it.message ?: "Last.fm rejected the scrobble.", it) }
            return
        }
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

    suspend fun setLoved(sessionKey: String, artist: String, title: String, loved: Boolean) {
        if (!config.isLastFmDirectConfigured) {
            backend.lastFmLove(sessionKey, artist, title, loved)
                .getOrElse { throw LastFmException(it.message ?: "Last.fm rejected the update.", it) }
            return
        }
        call(
            mapOf(
                "method" to if (loved) "track.love" else "track.unlove",
                "artist" to artist,
                "track" to title,
                "sk" to sessionKey
            )
        )
    }

    private suspend fun call(method: String, extra: Map<String, String>) =
        call(extra + ("method" to method))

    private suspend fun call(params: Map<String, String>): com.google.gson.JsonObject =
        withContext(Dispatchers.IO) {
            if (!isDirectConfigured()) {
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
