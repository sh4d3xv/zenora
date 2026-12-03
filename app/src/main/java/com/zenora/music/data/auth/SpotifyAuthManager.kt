package com.zenora.music.data.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import com.google.gson.Gson
import com.zenora.music.data.remote.IntegrationConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

@Singleton
class SpotifyAuthManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tokenStore: TokenStore,
    private val integrationConfig: IntegrationConfig,
    private val okHttpClient: OkHttpClient,
    private val gson: Gson
) {
    fun launchAuthorization(clientId: String): Result<Unit> = runCatching {
        require(clientId.isNotBlank()) { "Spotify Client ID is empty" }
        val verifier = generateVerifier()
        val state = generateState()
        tokenStore.savePkce(verifier, state)

        val url = Uri.parse("https://accounts.spotify.com/authorize").buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("scope", SCOPES)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", challenge(verifier))
            .appendQueryParameter("state", state)
            .appendQueryParameter("show_dialog", "true")
            .build()

        val intent = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .build()
        intent.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        intent.launchUrl(context, url)
    }

    suspend fun handleRedirect(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val error = uri.getQueryParameter("error")
            if (error != null) error("Spotify authorization rejected: $error")
            val code = uri.getQueryParameter("code")
                ?: error("Missing authorization code")
            val state = uri.getQueryParameter("state")
            val expectedState = tokenStore.readState()
            if (state == null || state != expectedState) error("OAuth state mismatch")
            val verifier = tokenStore.readVerifier() ?: error("Missing PKCE verifier")
            val clientId = integrationConfig.spotifyClientId()
            if (clientId.isBlank()) {
                error("Spotify is not configured. The app owner must provide a Client ID.")
            }

            val body = FormBody.Builder()
                .add("grant_type", "authorization_code")
                .add("code", code)
                .add("redirect_uri", REDIRECT_URI)
                .add("client_id", clientId)
                .add("code_verifier", verifier)
                .build()

            val request = Request.Builder()
                .url("https://accounts.spotify.com/api/token")
                .post(body)
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                val payload = response.body?.string().orEmpty()
                if (!response.isSuccessful) error("Token exchange failed (${response.code}): $payload")
                val token = gson.fromJson(payload, SpotifyTokenResponse::class.java)
                tokenStore.saveSpotify(
                    StoredTokens(
                        accessToken = token.accessToken,
                        refreshToken = token.refreshToken,
                        expiresAt = System.currentTimeMillis() + token.expiresIn * 1000L
                    )
                )
            }
            Unit
        }
    }

    suspend fun validAccessToken(clientId: String): String? = withContext(Dispatchers.IO) {
        val stored = tokenStore.readSpotify() ?: return@withContext null
        if (stored.expiresAt > System.currentTimeMillis() + 60_000L) {
            return@withContext stored.accessToken
        }
        val refresh = stored.refreshToken ?: return@withContext null
        runCatching {
            val body = FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("refresh_token", refresh)
                .add("client_id", clientId)
                .build()
            val request = Request.Builder()
                .url("https://accounts.spotify.com/api/token")
                .post(body)
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                val payload = response.body?.string().orEmpty()
                if (!response.isSuccessful) error("Refresh failed (${response.code})")
                val token = gson.fromJson(payload, SpotifyTokenResponse::class.java)
                tokenStore.saveSpotify(
                    StoredTokens(
                        accessToken = token.accessToken,
                        refreshToken = token.refreshToken ?: refresh,
                        expiresAt = System.currentTimeMillis() + token.expiresIn * 1000L
                    )
                )
                token.accessToken
            }
        }.getOrNull()
    }

    fun disconnect() = tokenStore.clearSpotify()

    fun isConnected(): Boolean = tokenStore.readSpotify() != null

    private fun generateVerifier(): String {
        val bytes = ByteArray(48)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun generateState(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun challenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    companion object {
        const val REDIRECT_URI = "zenora://spotify-callback"
        private const val SCOPES =
            "user-library-read playlist-read-private playlist-read-collaborative user-read-private"
    }
}

data class SpotifyTokenResponse(
    @com.google.gson.annotations.SerializedName("access_token") val accessToken: String,
    @com.google.gson.annotations.SerializedName("token_type") val tokenType: String?,
    @com.google.gson.annotations.SerializedName("expires_in") val expiresIn: Long,
    @com.google.gson.annotations.SerializedName("refresh_token") val refreshToken: String?,
    @com.google.gson.annotations.SerializedName("scope") val scope: String?
)
