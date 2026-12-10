package com.zenora.music.ui.screens.auth

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zenora.music.data.auth.YouTubeAuthHeaders
import com.zenora.music.ui.components.ZenoraButton
import com.zenora.music.ui.components.ZenoraTopBar
import com.zenora.music.ui.theme.TextPrimary
import com.zenora.music.ui.theme.TextSecondary
import com.zenora.music.ui.theme.TextTertiary
import kotlin.coroutines.resume
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Google's own sign-in page, hosted in-app.
 *
 * Users tap "Sign in", type their normal Google credentials on
 * `accounts.google.com`, and come back to YouTube Music. The app then keeps the
 * resulting cookie jar in encrypted storage; no API key, client secret or
 * password is ever requested by ZENORA itself.
 */
@Composable
fun YouTubeLoginScreen(
    onBack: () -> Unit,
    onSignedIn: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: YouTubeLoginViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()

    BackHandler { onBack() }

    LaunchedEffect(state) {
        val done = state as? YouTubeSignInState.Done ?: return@LaunchedEffect
        delay(400)
        onSignedIn(done.accountName)
    }

    val webView = remember {
        @SuppressLint("SetJavaScriptEnabled")
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                allowFileAccess = false
                allowContentAccess = false
                cacheMode = WebSettings.LOAD_DEFAULT
            }
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean {
                    val scheme = request.url.scheme.orEmpty()
                    // The login flow never needs file:, intent: or javascript:
                    // navigation, so keep those out of the embedded browser.
                    return scheme != "https" && scheme != "http"
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    CookieManager.getInstance().flush()
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    CookieManager.getInstance().flush()
                }
            }
            loadUrl("https://music.youtube.com/")
        }
    }

    DisposableEffect(webView) {
        onDispose {
            CookieManager.getInstance().flush()
            webView.stopLoading()
            webView.destroy()
        }
    }

    LaunchedEffect(webView, state) {
        if (state !is YouTubeSignInState.Waiting) return@LaunchedEffect
        while (isActive) {
            val url = webView.url.orEmpty()
            if (url.contains("music.youtube.com") && !url.contains("accounts.google.com")) {
                val cookie = CookieManager.getInstance().getCookie(url).orEmpty()
                if (YouTubeAuthHeaders.looksSignedIn(cookie)) {
                    val authUser = webView.evaluateString(
                        "(window.yt && window.yt.config_ && window.yt.config_.SESSION_INDEX) || '0'"
                    ).orEmpty().ifBlank { "0" }
                    val visitor = webView.evaluateString(
                        "(window.yt && window.yt.config_ && window.yt.config_.VISITOR_DATA) || ''"
                    )
                    viewModel.complete(cookie, authUser, visitor)
                    break
                }
            }
            delay(900)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        ZenoraTopBar(
            title = "YouTube Music",
            subtitle = "Sign in with your Google account",
            onBack = onBack
        )

        when (val current = state) {
            is YouTubeSignInState.Verifying -> StatusPanel(
                title = "Checking the session…",
                body = "Confirming the account with YouTube. This takes a second."
            )

            is YouTubeSignInState.Done -> StatusPanel(
                title = "Connected as ${current.accountName}",
                body = "Your recommendations, subscriptions and account library now load for this profile."
            )

            is YouTubeSignInState.Failed -> StatusPanel(
                title = "Sign-in did not complete",
                body = current.message,
                action = "Try again" to viewModel::retry
            )

            YouTubeSignInState.Waiting -> {
                Text(
                    "Use the page below to sign in. ZENORA never sees your password; " +
                        "it only receives the session cookies YouTube sets, and keeps " +
                        "them encrypted on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
                AndroidView(
                    factory = { webView },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
            }
        }
    }
}

@Composable
private fun StatusPanel(
    title: String,
    body: String,
    action: Pair<String, () -> Unit>? = null
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start
    ) {
        Text(text = title, style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
        Spacer(Modifier.height(8.dp))
        Text(text = body, style = MaterialTheme.typography.bodyMedium, color = TextTertiary)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            ZenoraButton(label = action.first, onClick = action.second)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
private suspend fun WebView.evaluateString(script: String): String? =
    suspendCancellableCoroutine { continuation ->
        evaluateJavascript(script) { raw ->
            val cleaned = raw?.trim()
                ?.trim('"')
                ?.takeIf { it.isNotEmpty() && it != "null" && it != "undefined" }
            if (continuation.isActive) continuation.resume(cleaned)
        }
    }
