package com.zenora.music.data.auth

import android.content.Context
import android.webkit.CookieManager
import com.zenora.music.data.remote.ytmusic.YtMusicClient
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the signed-in YouTube Music account.
 *
 * Signing in is a normal Google login on YouTube's own page; the app keeps the
 * resulting cookie jar encrypted and never asks the user for a key. Before a
 * session is stored it is proven against `account/account_menu`, so a rejected
 * or expired cookie can never be reported as connected.
 */
@Singleton
class YouTubeAccountManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tokenStore: TokenStore,
    private val ytMusicClient: YtMusicClient
) {

    val isConnected: Boolean get() = tokenStore.readYouTubeSession() != null

    fun accountName(): String? = tokenStore.readYouTubeSession()
        ?.accountName
        ?.takeIf { it.isNotBlank() }

    fun channelHandle(): String? = tokenStore.readYouTubeSession()?.channelHandle

    /**
     * Validates [cookie] against YouTube and stores it only when the account
     * menu answers with a real profile.
     */
    suspend fun completeSignIn(
        cookie: String,
        authUser: String = "0",
        visitorData: String? = null
    ): Result<String> = runCatching {
        if (!YouTubeAuthHeaders.looksSignedIn(cookie)) {
            throw IllegalStateException(
                "Sign-in did not finish. Make sure the page shows your account, then retry."
            )
        }
        val info = ytMusicClient.accountFor(cookie, authUser, visitorData)
            ?: throw IllegalStateException(
                "YouTube did not accept the sign-in. Try again, or use a different account."
            )
        tokenStore.saveYouTubeSession(
            YouTubeSession(
                cookie = cookie,
                accountName = info.name,
                authUser = authUser.filter { it.isDigit() }.ifBlank { "0" },
                visitorData = visitorData?.takeIf { it.isNotBlank() },
                channelHandle = info.channelHandle
            )
        )
        info.name
    }

    /**
     * Forgets the session. The encrypted store and the WebView cookie jar are
     * both cleared, so "Sign out" cannot silently sign the account back in on
     * the next visit to the login page.
     */
    fun signOut() {
        tokenStore.clearYouTubeSession()
        runCatching {
            val cookies = CookieManager.getInstance()
            cookies.removeAllCookies(null)
            cookies.flush()
        }
    }
}
