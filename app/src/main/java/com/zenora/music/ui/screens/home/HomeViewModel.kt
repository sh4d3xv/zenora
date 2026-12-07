package com.zenora.music.ui.screens.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zenora.music.data.prefs.SettingsRepository
import com.zenora.music.data.remote.ytmusic.YtItem
import com.zenora.music.data.remote.ytmusic.YtSection
import com.zenora.music.data.repository.MusicRepository
import com.zenora.music.data.repository.PlaylistRepository
import com.zenora.music.data.repository.YtMusicRepository
import com.zenora.music.domain.ScanState
import com.zenora.music.domain.model.Album
import com.zenora.music.domain.model.Artist
import com.zenora.music.domain.model.ListeningStats
import com.zenora.music.domain.model.Playlist
import com.zenora.music.domain.model.Track
import com.zenora.music.util.hasAudioPermission
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface TrendingState {
    data object Loading : TrendingState
    data class Ready(val sections: List<YtSection>) : TrendingState
    data class Failed(val message: String) : TrendingState
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val musicRepository: MusicRepository,
    playlistRepository: PlaylistRepository,
    private val ytMusicRepository: YtMusicRepository,
    private val settingsRepository: SettingsRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val recentlyPlayed: StateFlow<List<Track>> = musicRepository.recentlyPlayed
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val recentlyAdded: StateFlow<List<Track>> = musicRepository.recentlyAdded
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favorites: StateFlow<List<Track>> = musicRepository.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Saved tracks that have not been played for a month, oldest first. */
    val forgottenFavorites: StateFlow<List<Track>> = musicRepository.forgottenFavorites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _quickPicks = MutableStateFlow<List<Track>>(emptyList())
    val quickPicks: StateFlow<List<Track>> = _quickPicks.asStateFlow()

    val albums: StateFlow<List<Album>> = musicRepository.albums
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val artists: StateFlow<List<Artist>> = musicRepository.artists
        .map { list -> list.sortedByDescending { it.trackCount }.take(12) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val stats: StateFlow<ListeningStats> = musicRepository.stats
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListeningStats())

    val playlists: StateFlow<List<Playlist>> = playlistRepository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Deterministic library mix; labelled honestly as "from your library". */
    val madeForYou: StateFlow<List<Track>> = combine(favorites, recentlyAdded) { favs, added ->
        (favs + added).distinctBy { it.id }.take(12)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    private val _trending = MutableStateFlow<TrendingState>(TrendingState.Loading)
    val trending: StateFlow<TrendingState> = _trending.asStateFlow()

    private var trendingLoaded = false
    private var trendingInFlight = false

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { settings ->
                if (settings.scanOnStart && _scanState.value is ScanState.Idle) {
                    maybeScan(force = false)
                }
            }
        }
        loadTrending()
        refreshQuickPicks()
    }

    /** Reshuffles the Quick picks shelf without waiting for a library change. */
    fun refreshQuickPicks() {
        viewModelScope.launch {
            _quickPicks.value = musicRepository.quickPicks()
        }
    }

    fun loadTrending(force: Boolean = false) {
        if (!force && trendingLoaded) return
        // Already in flight from init: never issue the same charts request twice.
        if (!force && trendingInFlight) return
        trendingInFlight = true
        viewModelScope.launch {
            _trending.value = TrendingState.Loading
            ytMusicRepository.charts()
                .onSuccess { page ->
                    val sections = buildList {
                        page.sections.forEach { if (it.items.isNotEmpty()) add(it) }
                        if (page.tracks.isNotEmpty()) add(YtSection("Trending now", page.tracks))
                    }
                    trendingLoaded = sections.isNotEmpty()
                    _trending.value = TrendingState.Ready(sections)
                }
                .onFailure {
                    _trending.value = TrendingState.Failed(
                        it.message ?: "YouTube Music is unavailable right now"
                    )
                }
            trendingInFlight = false
        }
    }

    fun saveRemote(item: YtItem) {
        viewModelScope.launch { ytMusicRepository.saveTrack(item) }
    }

    fun scan() = maybeScan(force = true)

    private fun maybeScan(force: Boolean) {
        if (!context.hasAudioPermission()) return
        if (!force && _scanState.value is ScanState.Scanning) return
        viewModelScope.launch {
            _scanState.value = ScanState.Scanning
            musicRepository.refreshLibrary()
                .onSuccess {
                    _scanState.value = ScanState.Done(it)
                    refreshQuickPicks()
                }
                .onFailure { _scanState.value = ScanState.Failed(it.message ?: "Library scan failed") }
        }
    }

    fun clearScanMessage() {
        _scanState.value = ScanState.Idle
    }
}
