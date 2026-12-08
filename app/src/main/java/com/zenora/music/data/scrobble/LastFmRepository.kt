package com.zenora.music.data.scrobble

import com.zenora.music.data.auth.TokenStore
import com.zenora.music.data.prefs.SettingsRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Last.fm account flow. ZENORA never sees the user's Last.fm password: the app
 * opens Last.fm's own authorisation page, the user approves, Last.fm redirects
 * back to `zenora://lastfm`, and only the resulting session key is stored.
 */
@Singleton
class LastFmRepository @Inject constructor(
    private val client: LastFmClient,
    private val tokenStore: TokenStore,
    private val settingsRepository: SettingsRepository
) {

    fun isConfigured(): Boolean = client.isConfigured()

    fun isConnected(): Boolean = !tokenStore.readLastFmSession().isNullOrBlank()

    fun username(): String = tokenStore.readLastFmUser().orEmpty()

    /** Starts the web authorisation flow and returns the URL to open. */
    suspend fun beginAuth(): Result<String> = runCatching {
        if (!isConfigured()) {
            error("Last.fm is not configured. Set the build keys or the backend credentials.")
        }
        val start = client.beginAuth(CALLBACK)
        tokenStore.saveLastFmToken(start.token)
        start.url
    }

    /** Completes the flow with the token echoed back by Last.fm. */
    suspend fun completeAuth(token: String): Result<String> = runCatching {
        val expected = tokenStore.readLastFmToken()
        if (expected != null && expected != token) {
            error("This authorisation link has expired. Start the connection again.")
        }
        val session = client.getSession(token)
        tokenStore.saveLastFm(session.sessionKey, session.username)
        tokenStore.saveLastFmToken("")
        settingsRepository.setLastFmAccount(true, session.username)
        session.username
    }

    suspend fun disconnect() {
        tokenStore.clearLastFm()
        settingsRepository.setLastFmAccount(false, "")
    }

    companion object {
        const val CALLBACK = "zenora://lastfm"
    }
}
