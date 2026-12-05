package com.zenora.music.data.scrobble

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.zenora.music.domain.model.Track
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class ListenBrainzException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * ListenBrainz open API client.
 *
 * Any user can create a token at listenbrainz.org; ZENORA stores it encrypted
 * and sends it only to api.listenbrainz.org. There is no application secret, so
 * the integration works without owner configuration.
 */
@Singleton
class ListenBrainzClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val gson: Gson
) {

    suspend fun validateToken(token: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = token.trim()
            if (trimmed.isBlank()) throw ListenBrainzException("Paste your ListenBrainz token first.")
            val request = Request.Builder()
                .url("$API_URL/1/validate-token")
                .header("Authorization", "Token $trimmed")
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                val root = runCatching { JsonParser.parseString(text).asJsonObject }.getOrNull()
                if (!response.isSuccessful || root == null) {
                    throw ListenBrainzException("ListenBrainz rejected the token (${response.code}).")
                }
                if (root.get("valid")?.asBoolean != true) {
                    throw ListenBrainzException("That token is not valid.")
                }
                root.get("user_name")?.asString?.takeIf { it.isNotBlank() } ?: "ListenBrainz"
            }
        }
    }

    suspend fun submitNowPlaying(token: String, track: Track): Result<Unit> =
        submit(token, ListenBrainzPayload.nowPlaying(track))

    suspend fun submitListen(token: String, track: Track, listenedAtSeconds: Long): Result<Unit> =
        submit(token, ListenBrainzPayload.single(track, listenedAtSeconds))

    private suspend fun submit(token: String, payload: JsonObject): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = token.trim()
                if (trimmed.isBlank()) throw ListenBrainzException("ListenBrainz is not connected.")
                val request = Request.Builder()
                    .url("$API_URL/1/submit-listens")
                    .header("Authorization", "Token $trimmed")
                    .header("User-Agent", USER_AGENT)
                    .header("Content-Type", "application/json")
                    .post(gson.toJson(payload).toRequestBody(JSON))
                    .build()
                okHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val detail = response.body?.string().orEmpty().take(160)
                        throw ListenBrainzException(
                            "ListenBrainz rejected the listen (${response.code})${
                                if (detail.isBlank()) "" else ": $detail"
                            }"
                        )
                    }
                }
            }.recoverCatching { error ->
                if (error is IOException) {
                    throw ListenBrainzException("ListenBrainz is unreachable right now.", error)
                }
                throw error
            }
        }

    private companion object {
        const val API_URL = "https://api.listenbrainz.org"
        const val USER_AGENT = "ZENORA/2.0 (Android)"
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
