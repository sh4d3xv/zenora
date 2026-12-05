package com.zenora.music.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zenora.music.data.prefs.AppSettings
import com.zenora.music.data.prefs.SettingsRepository
import com.zenora.music.data.remote.IntegrationConfig
import com.zenora.music.data.repository.MusicRepository
import com.zenora.music.data.repository.SpotifyRepository
import com.zenora.music.domain.model.ListeningStats
import com.zenora.music.domain.model.TopArtist
import com.zenora.music.domain.model.TopTrack
import com.zenora.music.domain.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ServiceAction {
    data object Idle : ServiceAction
    data object Working : ServiceAction
    data class Message(val text: String, val isError: Boolean = false) : ServiceAction
}

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val musicRepository: MusicRepository,
    private val spotifyRepository: SpotifyRepository,
    private val integrationConfig: IntegrationConfig,
    settingsRepository: SettingsRepository
) : ViewModel() {

    private val _spotifyConfigured = MutableStateFlow(spotifyRepository.isConnected())
    val spotifyConfigured: StateFlow<Boolean> = _spotifyConfigured.asStateFlow()

    init {
        viewModelScope.launch {
            _spotifyConfigured.value = integrationConfig.spotifyClientId().isNotBlank() ||
                spotifyRepository.isConnected()
        }
    }

    val stats: StateFlow<ListeningStats> = musicRepository.stats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListeningStats())

    val topTracks: StateFlow<List<TopTrack>> = musicRepository.topTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val topArtists: StateFlow<List<TopArtist>> = musicRepository.topArtists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentlyPlayed: StateFlow<List<Track>> = musicRepository.recentlyPlayed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<AppSettings> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    private val _action = MutableStateFlow<ServiceAction>(ServiceAction.Idle)
    val action: StateFlow<ServiceAction> = _action.asStateFlow()

    fun connectSpotify() {
        viewModelScope.launch {
            _action.value = ServiceAction.Working
            spotifyRepository.connect()
                .onSuccess {
                    _action.value = ServiceAction.Message(
                        "Spotify authorization opened. Return to ZENORA after approving access."
                    )
                }
                .onFailure {
                    _action.value = ServiceAction.Message(
                        it.message ?: "Could not start Spotify authorization",
                        isError = true
                    )
                }
        }
    }

    fun importSpotify() {
        viewModelScope.launch {
            _action.value = ServiceAction.Working
            spotifyRepository.importLibrary()
                .onSuccess { summary ->
                    _action.value = ServiceAction.Message(
                        "Imported ${summary.tracks} tracks across ${summary.playlists} playlists."
                    )
                }
                .onFailure {
                    _action.value = ServiceAction.Message(
                        it.message ?: "Spotify import failed",
                        isError = true
                    )
                }
        }
    }

    fun disconnectSpotify() {
        viewModelScope.launch {
            spotifyRepository.disconnect()
            _action.value = ServiceAction.Message("Spotify disconnected.")
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            runCatching { musicRepository.clearHistory() }
                .onSuccess {
                    _action.value = ServiceAction.Message("Play history cleared.")
                }
                .onFailure {
                    _action.value = ServiceAction.Message(
                        it.message ?: "Could not clear history",
                        isError = true
                    )
                }
        }
    }

    fun clearAction() {
        _action.value = ServiceAction.Idle
    }
}
