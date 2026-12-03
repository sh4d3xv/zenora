package com.zenora.music.data.remote

import com.zenora.music.BuildConfig
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import com.google.gson.JsonParser

/**
 * Resolves owner-level integration configuration.
 *
 * Spotify's client id is a public OAuth identifier (never a secret). It is
 * baked into the build from local.properties, or fetched once from the
 * optional ZENORA backend `/config` endpoint. Users never type it.
 */
@Singleton
class IntegrationConfig @Inject constructor(
    private val okHttpClient: OkHttpClient
) {

    val backendUrl: String = BuildConfig.ZENORA_BACKEND_URL.trim().trimEnd('/')

    @Volatile
    private var cachedClientId: String? = null

    val isBackendConfigured: Boolean get() = backendUrl.isNotBlank()

    /** Last.fm application credentials (owner-level, never user-entered). */
    val lastFmApiKey: String = BuildConfig.ZENORA_LASTFM_API_KEY.trim()
    val lastFmSecret: String = BuildConfig.ZENORA_LASTFM_SECRET.trim()

    val isLastFmConfigured: Boolean
        get() = lastFmApiKey.isNotBlank() && lastFmSecret.isNotBlank()

    suspend fun spotifyClientId(): String {
        cachedClientId?.let { return it }

        val fromBuild = BuildConfig.ZENORA_SPOTIFY_CLIENT_ID.trim()
        if (fromBuild.isNotBlank()) {
            cachedClientId = fromBuild
            return fromBuild
        }

        if (backendUrl.isNotBlank()) {
            val remote = withContext(Dispatchers.IO) { fetchBackendClientId() }
            if (!remote.isNullOrBlank()) {
                cachedClientId = remote
                return remote
            }
        }
        return ""
    }

    private fun fetchBackendClientId(): String? = runCatching {
        val request = Request.Builder()
            .url("$backendUrl/config")
            .header("Accept", "application/json")
            .get()
            .build()
        okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val root = JsonParser.parseString(response.body?.string().orEmpty())
            if (!root.isJsonObject) return null
            root.asJsonObject
                .getAsJsonObject("spotify")
                ?.get("clientId")
                ?.takeIf { it.isJsonPrimitive }
                ?.asString
        }
    }.getOrNull()
}
