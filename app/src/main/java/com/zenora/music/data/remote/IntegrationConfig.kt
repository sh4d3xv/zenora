package com.zenora.music.data.remote

import com.zenora.music.BuildConfig
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import com.google.gson.JsonParser

/**
 * What the optional ZENORA backend says it can do.
 *
 * The client asks once and caches the answer; the document contains only
 * capability booleans and public OAuth identifiers, never a secret. A build
 * that ships its own credentials does not need the backend at all.
 */
data class BackendCapabilities(
    val reachable: Boolean = false,
    val spotifyClientId: String? = null,
    val lastFm: Boolean = false,
    val translation: Boolean = false,
    val recognition: Boolean = false
) {
    val hasAnything: Boolean get() = lastFm || translation || recognition
}

/**
 * Resolves owner-level integration configuration.
 *
 * Spotify's client id is a public OAuth identifier (never a secret). It is
 * baked into the build from local.properties, or fetched once from the
 * optional ZENORA backend `/config` endpoint. Users never type it.
 *
 * Last.fm can work two ways:
 *  - directly, with the build's own API key/secret (`ZENORA_LASTFM_*`), or
 *  - through the backend proxy so the shared secret never ships in the APK.
 */
@Singleton
class IntegrationConfig @Inject constructor(
    private val okHttpClient: OkHttpClient
) {

    val backendUrl: String = BuildConfig.ZENORA_BACKEND_URL.trim().trimEnd('/')

    private val cachedCapabilities = AtomicReference<BackendCapabilities?>(null)

    val isBackendConfigured: Boolean get() = backendUrl.isNotBlank()

    /** Last.fm application credentials baked into this build (owner-level). */
    val lastFmApiKey: String = BuildConfig.ZENORA_LASTFM_API_KEY.trim()
    val lastFmSecret: String = BuildConfig.ZENORA_LASTFM_SECRET.trim()

    val isLastFmDirectConfigured: Boolean
        get() = lastFmApiKey.isNotBlank() && lastFmSecret.isNotBlank()

    /** True when Last.fm can be used through either path. */
    suspend fun isLastFmAvailable(): Boolean =
        isLastFmDirectConfigured || capabilities().lastFm

    suspend fun capabilities(refresh: Boolean = false): BackendCapabilities {
        if (isBackendConfigured) {
            if (!refresh) cachedCapabilities.get()?.let { return it }
            val fetched = withContext(Dispatchers.IO) { fetchCapabilities() }
            if (fetched.reachable) {
                cachedCapabilities.set(fetched)
                return fetched
            }
            // Keep a previously fetched document if the network blipped.
            cachedCapabilities.get()?.let { return it }
        }
        return BackendCapabilities(
            reachable = false,
            spotifyClientId = BuildConfig.ZENORA_SPOTIFY_CLIENT_ID.trim().ifBlank { null }
        )
    }

    suspend fun spotifyClientId(): String {
        val fromBuild = BuildConfig.ZENORA_SPOTIFY_CLIENT_ID.trim()
        if (fromBuild.isNotBlank()) return fromBuild
        return capabilities().spotifyClientId.orEmpty()
    }

    private fun fetchCapabilities(): BackendCapabilities {
        val request = Request.Builder()
            .url("$backendUrl/config")
            .header("Accept", "application/json")
            .get()
            .build()
        return runCatching {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use BackendCapabilities()
                val root = JsonParser.parseString(response.body?.string().orEmpty())
                if (!root.isJsonObject) return@use BackendCapabilities()
                val json = root.asJsonObject
                val features = json.getAsJsonObject("features")
                BackendCapabilities(
                    reachable = json.get("ok")?.let { it.isJsonPrimitive && it.asBoolean } ?: false,
                    spotifyClientId = json.getAsJsonObject("spotify")
                        ?.get("clientId")
                        ?.takeIf { it.isJsonPrimitive }
                        ?.let { runCatching { it.asString }.getOrNull() }
                        ?.takeIf { it.isNotBlank() },
                    lastFm = json.getAsJsonObject("lastfm")
                        ?.get("configured")
                        ?.let { runCatching { it.asBoolean }.getOrDefault(false) }
                        ?: false,
                    translation = features?.get("translation")
                        ?.let { runCatching { it.asBoolean }.getOrDefault(false) }
                        ?: false,
                    recognition = features?.get("recognition")
                        ?.let { runCatching { it.asBoolean }.getOrDefault(false) }
                        ?: false
                )
            }
        }.getOrDefault(BackendCapabilities())
    }
}
