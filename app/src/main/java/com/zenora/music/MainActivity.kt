package com.zenora.music

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import com.zenora.music.data.prefs.SettingsRepository
import com.zenora.music.data.repository.SpotifyRepository
import com.zenora.music.data.scrobble.LastFmRepository
import com.zenora.music.ui.ZenoraRoot
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var spotifyRepository: SpotifyRepository

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var lastFmRepository: LastFmRepository

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        requestNotificationPermissionIfNeeded()
        handleIntent(intent)
        setContent {
            ZenoraRoot()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun handleIntent(intent: Intent?) {
        val uri: Uri = intent?.data ?: return
        if (uri.scheme == "zenora" && uri.host == "lastfm") {
            val token = uri.getQueryParameter("token")
            if (token.isNullOrBlank()) {
                Toast.makeText(this, "Last.fm did not return a token.", Toast.LENGTH_LONG).show()
                return
            }
            lifecycleScope.launch {
                lastFmRepository.completeAuth(token)
                    .onSuccess { username ->
                        Toast.makeText(
                            this@MainActivity,
                            "Last.fm connected as $username",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    .onFailure {
                        Toast.makeText(
                            this@MainActivity,
                            it.message ?: "Last.fm authorization failed",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
            return
        }
        if (uri.scheme == "zenora" && uri.host == "spotify-callback") {
            lifecycleScope.launch {
                spotifyRepository.handleRedirect(uri)
                    .onSuccess {
                        settingsRepository.setSpotifyConnected(true)
                        Toast.makeText(
                            this@MainActivity,
                            "Spotify connected. Import your library from Settings.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    .onFailure {
                        Toast.makeText(
                            this@MainActivity,
                            it.message ?: "Spotify authorization failed",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
        }
    }
}
