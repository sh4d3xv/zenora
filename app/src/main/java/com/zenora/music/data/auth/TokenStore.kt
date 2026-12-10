package com.zenora.music.data.auth

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class StoredTokens(
    val accessToken: String,
    val refreshToken: String?,
    val expiresAt: Long
)

@Singleton
class TokenStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "zenora_secure_tokens",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun saveSpotify(tokens: StoredTokens) {
        prefs.edit()
            .putString(KEY_ACCESS, tokens.accessToken)
            .putString(KEY_REFRESH, tokens.refreshToken)
            .putLong(KEY_EXPIRES, tokens.expiresAt)
            .apply()
    }

    fun readSpotify(): StoredTokens? {
        val access = prefs.getString(KEY_ACCESS, null) ?: return null
        return StoredTokens(
            accessToken = access,
            refreshToken = prefs.getString(KEY_REFRESH, null),
            expiresAt = prefs.getLong(KEY_EXPIRES, 0L)
        )
    }

    fun clearSpotify() {
        prefs.edit()
            .remove(KEY_ACCESS)
            .remove(KEY_REFRESH)
            .remove(KEY_EXPIRES)
            .remove(KEY_VERIFIER)
            .remove(KEY_STATE)
            .apply()
    }

    // ---- YouTube Music account -----------------------------------------
    fun saveYouTubeSession(session: YouTubeSession) {
        prefs.edit()
            .putString(KEY_YT_COOKIE, session.cookie)
            .putString(KEY_YT_ACCOUNT, session.accountName)
            .putString(KEY_YT_AUTH_USER, session.authUser)
            .putString(KEY_YT_VISITOR, session.visitorData)
            .putString(KEY_YT_HANDLE, session.channelHandle)
            .apply()
    }

    fun readYouTubeSession(): YouTubeSession? {
        val cookie = prefs.getString(KEY_YT_COOKIE, null) ?: return null
        return YouTubeSession(
            cookie = cookie,
            accountName = prefs.getString(KEY_YT_ACCOUNT, null).orEmpty(),
            authUser = prefs.getString(KEY_YT_AUTH_USER, null)?.takeIf { it.isNotBlank() } ?: "0",
            visitorData = prefs.getString(KEY_YT_VISITOR, null),
            channelHandle = prefs.getString(KEY_YT_HANDLE, null)
        )
    }

    fun clearYouTubeSession() {
        prefs.edit()
            .remove(KEY_YT_COOKIE)
            .remove(KEY_YT_ACCOUNT)
            .remove(KEY_YT_AUTH_USER)
            .remove(KEY_YT_VISITOR)
            .remove(KEY_YT_HANDLE)
            .apply()
    }

    /** Stable, non-reversible tag used to keep one account's cache separate. */
    fun youtubeAccountTag(): String = readYouTubeSession()
        ?.let { YouTubeAuthHeaders.sha1Hex(it.accountName + "|" + it.authUser).take(12) }
        ?: "guest"

    // ---- Last.fm -------------------------------------------------------
    fun saveLastFm(sessionKey: String, username: String) {
        prefs.edit()
            .putString(KEY_LASTFM_SESSION, sessionKey)
            .putString(KEY_LASTFM_USER, username)
            .apply()
    }

    fun readLastFmSession(): String? = prefs.getString(KEY_LASTFM_SESSION, null)
    fun readLastFmUser(): String? = prefs.getString(KEY_LASTFM_USER, null)

    fun saveLastFmToken(token: String) =
        prefs.edit().putString(KEY_LASTFM_TOKEN, token).apply()

    fun readLastFmToken(): String? = prefs.getString(KEY_LASTFM_TOKEN, null)

    fun clearLastFm() {
        prefs.edit()
            .remove(KEY_LASTFM_SESSION)
            .remove(KEY_LASTFM_USER)
            .remove(KEY_LASTFM_TOKEN)
            .apply()
    }

    // ---- ListenBrainz --------------------------------------------------
    fun saveListenBrainz(token: String, username: String) {
        prefs.edit()
            .putString(KEY_LISTENBRAINZ_TOKEN, token.trim())
            .putString(KEY_LISTENBRAINZ_USER, username)
            .apply()
    }

    fun readListenBrainzToken(): String? = prefs.getString(KEY_LISTENBRAINZ_TOKEN, null)
    fun readListenBrainzUser(): String? = prefs.getString(KEY_LISTENBRAINZ_USER, null)

    fun clearListenBrainz() {
        prefs.edit()
            .remove(KEY_LISTENBRAINZ_TOKEN)
            .remove(KEY_LISTENBRAINZ_USER)
            .apply()
    }

    // ---- Lyrics translation (user-supplied keys) -----------------------
    fun saveTranslationKey(provider: String, key: String) =
        prefs.edit().putString("translation_key_$provider", key.trim()).apply()

    fun readTranslationKey(provider: String): String? =
        prefs.getString("translation_key_$provider", null)

    fun saveTranslationBaseUrl(url: String) =
        prefs.edit().putString(KEY_TRANSLATION_BASE, url.trim()).apply()

    fun readTranslationBaseUrl(): String? = prefs.getString(KEY_TRANSLATION_BASE, null)

    fun savePkce(verifier: String, state: String) {
        prefs.edit().putString(KEY_VERIFIER, verifier).putString(KEY_STATE, state).apply()
    }

    fun readVerifier(): String? = prefs.getString(KEY_VERIFIER, null)
    fun readState(): String? = prefs.getString(KEY_STATE, null)

    private companion object {
        const val KEY_ACCESS = "spotify_access"
        const val KEY_REFRESH = "spotify_refresh"
        const val KEY_EXPIRES = "spotify_expires"
        const val KEY_LASTFM_SESSION = "lastfm_session"
        const val KEY_LASTFM_USER = "lastfm_user"
        const val KEY_LASTFM_TOKEN = "lastfm_token"
        const val KEY_LISTENBRAINZ_TOKEN = "listenbrainz_token"
        const val KEY_LISTENBRAINZ_USER = "listenbrainz_user"
        const val KEY_TRANSLATION_BASE = "translation_base_url"
        const val KEY_YT_COOKIE = "youtube_cookie"
        const val KEY_YT_ACCOUNT = "youtube_account"
        const val KEY_YT_AUTH_USER = "youtube_auth_user"
        const val KEY_YT_VISITOR = "youtube_visitor"
        const val KEY_YT_HANDLE = "youtube_handle"
        const val KEY_VERIFIER = "spotify_verifier"
        const val KEY_STATE = "spotify_state"
    }
}
