/*
 * ZENORA — GPL-3.0
 * Thin client for the optional ZENORA backend (Supabase Edge Functions).
 *
 * Only endpoints that keep a secret on the server live here: the Last.fm
 * shared secret and the AI translation keys. Everything else in the app talks
 * to public endpoints directly, so the app still works with no backend.
 */
package com.zenora.music.data.remote.zenora

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.zenora.music.data.remote.IntegrationConfig
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class BackendException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Result of asking the backend to start a Last.fm web authorisation. */
data class LastFmAuthStart(val token: String, val url: String)

/** Result of exchanging a Last.fm token for a user session. */
data class LastFmAuthSession(val sessionKey: String, val username: String)

@Singleton
class ZenoraBackendClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val config: IntegrationConfig,
    private val gson: Gson
) {

    val isConfigured: Boolean get() = config.isBackendConfigured

    // ------------------------------------------------------------- Last.fm

    suspend fun beginLastFmAuth(callback: String): Result<LastFmAuthStart> = runCatching {
        val json = post(
            "lastfm",
            mapOf("action" to "authUrl", "callback" to callback)
        )
        val token = json.stringOrEmpty("token")
        val url = json.stringOrEmpty("url")
        if (token.isBlank() || url.isBlank()) {
            throw BackendException("The backend did not return a Last.fm authorisation link.")
        }
        LastFmAuthStart(token, url)
    }

    suspend fun completeLastFmAuth(token: String): Result<LastFmAuthSession> = runCatching {
        val json = post("lastfm", mapOf("action" to "session", "token" to token))
        val sessionKey = json.stringOrEmpty("sessionKey")
        if (sessionKey.isBlank()) {
            throw BackendException("The backend did not return a Last.fm session.")
        }
        LastFmAuthSession(sessionKey, json.stringOrEmpty("username"))
    }

    suspend fun lastFmNowPlaying(
        sessionKey: String,
        artist: String,
        title: String,
        album: String?,
        durationMs: Long
    ): Result<Unit> = runCatching {
        post(
            "lastfm",
            buildMap {
                put("action", "nowplaying")
                put("sessionKey", sessionKey)
                put("artist", artist)
                put("track", title)
                album?.takeIf { it.isNotBlank() }?.let { put("album", it) }
                put("durationSeconds", durationMs / 1000L)
            }
        )
        Unit
    }

    suspend fun lastFmScrobble(
        sessionKey: String,
        artist: String,
        title: String,
        album: String?,
        durationMs: Long,
        playedAtSeconds: Long
    ): Result<Unit> = runCatching {
        post(
            "lastfm",
            buildMap {
                put("action", "scrobble")
                put("sessionKey", sessionKey)
                put("artist", artist)
                put("track", title)
                album?.takeIf { it.isNotBlank() }?.let { put("album", it) }
                put("durationSeconds", durationMs / 1000L)
                put("playedAtSeconds", playedAtSeconds)
            }
        )
        Unit
    }

    suspend fun lastFmLove(
        sessionKey: String,
        artist: String,
        title: String,
        loved: Boolean
    ): Result<Unit> = runCatching {
        post(
            "lastfm",
            mapOf(
                "action" to if (loved) "love" else "unlove",
                "sessionKey" to sessionKey,
                "artist" to artist,
                "track" to title
            )
        )
        Unit
    }

    // ---------------------------------------------------------- translation

    /**
     * Translates lyric lines through the server-side engine. Returns exactly
     * one string per input line; the caller compares sizes and fails loudly
     * when a provider breaks that contract.
     */
    suspend fun translate(
        lines: List<String>,
        targetLanguage: String,
        engine: String,
        model: String?
    ): Result<List<String>> = runCatching {
        val json = post(
            "translate",
            buildMap {
                put("lines", lines)
                put("target", targetLanguage)
                put("engine", engine)
                model?.takeIf { it.isNotBlank() }?.let { put("model", it) }
            }
        )
        val array = json.getAsJsonArray("lines")
            ?: throw BackendException("The translation backend returned no lines.")
        val translated = array.map { it.asString }
        if (translated.size != lines.size) {
            throw BackendException("The translation backend returned a different number of lines.")
        }
        translated
    }

    // ------------------------------------------------------------- internals

    private suspend fun post(path: String, payload: Map<String, Any?>): JsonObject =
        withContext(Dispatchers.IO) {
            val url = config.backendUrl
            if (url.isBlank()) {
                throw BackendException("The ZENORA backend is not configured in this build.")
            }
            val body = gson.toJson(payload)
                .toRequestBody(JSON_MEDIA_TYPE)
            val request = Request.Builder()
                .url("$url/$path")
                .post(body)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json")
                .build()

            val response = try {
                okHttpClient.newCall(request).execute()
            } catch (error: java.io.IOException) {
                throw BackendException("The ZENORA backend is unreachable right now.", error)
            }

            response.use {
                val text = it.body?.string().orEmpty()
                val root = runCatching { JsonParser.parseString(text) }.getOrNull()
                    ?: throw BackendException("The backend returned an unexpected response (${it.code}).")
                if (!root.isJsonObject) {
                    throw BackendException("The backend returned an unexpected response (${it.code}).")
                }
                val json = root.asJsonObject
                val ok = json.get("ok")?.let { flag ->
                    runCatching { flag.asBoolean }.getOrDefault(false)
                } ?: false
                if (!it.isSuccessful || !ok) {
                    val message = json.getAsJsonObject("error")
                        ?.get("message")
                        ?.let { value -> runCatching { value.asString }.getOrNull() }
                        ?: "The backend rejected the request (${it.code})."
                    throw BackendException(message)
                }
                json
            }
        }

    private fun JsonObject.stringOrEmpty(key: String): String =
        runCatching { get(key)?.asString.orEmpty() }.getOrDefault("")

    private companion object {
        val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
