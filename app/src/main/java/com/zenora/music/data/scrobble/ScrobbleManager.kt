package com.zenora.music.data.scrobble

import com.zenora.music.data.auth.TokenStore
import com.zenora.music.data.prefs.SettingsRepository
import com.zenora.music.domain.model.Track
import com.zenora.music.playback.PlaybackConnection
import com.zenora.music.playback.PlayerUiState
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * Bridges playback state to Last.fm and ListenBrainz.
 *
 * One "now playing" update per track, and at most one completed listen per play
 * of a track, following Last.fm's own 50%/4-minute rule for both services.
 * Failures are swallowed: scrobbling must never interrupt playback or surface a
 * dialog.
 */
@Singleton
class ScrobbleManager @Inject constructor(
    private val connection: PlaybackConnection,
    private val lastFmClient: LastFmClient,
    private val listenBrainzClient: ListenBrainzClient,
    private val tokenStore: TokenStore,
    private val settingsRepository: SettingsRepository
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private var lastTrackId: String? = null
    private var startedAtMs: Long = 0L
    private var scrobbled = false
    private var nowPlayingSent = false

    fun start() {
        if (job != null) return
        job = scope.launch {
            connection.state
                .catch { /* playback observation must never crash the app */ }
                .collect { state -> onState(state) }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    private suspend fun onState(state: PlayerUiState) {
        val track = state.current
        if (track == null) {
            reset()
            return
        }
        if (track.id != lastTrackId) {
            reset()
            lastTrackId = track.id
            startedAtMs = System.currentTimeMillis()
        }
        if (state.isPlaying) {
            sendNowPlaying(track)
        }
        if (!scrobbled && ScrobbleRules.shouldScrobble(state.positionMs, state.durationMs)) {
            scrobbled = true
            sendScrobble(track)
        }
    }

    private suspend fun sendNowPlaying(track: Track) {
        if (nowPlayingSent) return
        val settings = settingsSnapshot()
        val lastFm = lastFmEnabled(settings)
        val listenBrainz = listenBrainzEnabled(settings)
        if (!lastFm && !listenBrainz) return
        nowPlayingSent = true

        if (lastFm) {
            val session = tokenStore.readLastFmSession()
            if (session != null) {
                runCatching {
                    lastFmClient.updateNowPlaying(
                        sessionKey = session,
                        artist = track.artist,
                        title = track.title,
                        album = track.album,
                        durationMs = track.durationMs
                    )
                }
            }
        }
        if (listenBrainz) {
            val token = tokenStore.readListenBrainzToken()
            if (token != null) {
                runCatching { listenBrainzClient.submitNowPlaying(token, track) }
            }
        }
    }

    private suspend fun sendScrobble(track: Track) {
        if (!ScrobbleRules.isScrobbable(track)) return
        val settings = settingsSnapshot()
        val lastFm = lastFmEnabled(settings)
        val listenBrainz = listenBrainzEnabled(settings)
        if (!lastFm && !listenBrainz) return
        val playedAt = (startedAtMs / 1000L).coerceAtLeast(1L)

        if (lastFm) {
            val session = tokenStore.readLastFmSession()
            if (session != null) {
                runCatching {
                    lastFmClient.scrobble(
                        sessionKey = session,
                        artist = track.artist,
                        title = track.title,
                        album = track.album,
                        durationMs = track.durationMs,
                        playedAtSeconds = playedAt
                    )
                }
            }
        }
        if (listenBrainz) {
            val token = tokenStore.readListenBrainzToken()
            if (token != null) {
                runCatching { listenBrainzClient.submitListen(token, track, playedAt) }
            }
        }
    }

    private suspend fun settingsSnapshot() = runCatching {
        settingsRepository.settingsSnapshot()
    }.getOrNull()

    private fun lastFmEnabled(settings: com.zenora.music.data.prefs.AppSettings?): Boolean =
        settings?.lastFmConnected == true &&
            lastFmClient.isConfigured() &&
            !tokenStore.readLastFmSession().isNullOrBlank()

    private fun listenBrainzEnabled(settings: com.zenora.music.data.prefs.AppSettings?): Boolean =
        settings?.listenBrainzConnected == true &&
            !tokenStore.readListenBrainzToken().isNullOrBlank()

    private fun reset() {
        lastTrackId = null
        startedAtMs = 0L
        scrobbled = false
        nowPlayingSent = false
    }
}
