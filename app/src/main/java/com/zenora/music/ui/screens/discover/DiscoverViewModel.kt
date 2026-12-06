package com.zenora.music.ui.screens.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zenora.music.data.repository.MusicRepository
import com.zenora.music.data.repository.PlaylistRepository
import com.zenora.music.data.repository.YtMusicRepository
import com.zenora.music.data.remote.ytmusic.YtItem
import com.zenora.music.data.remote.ytmusic.YtSection
import com.zenora.music.domain.model.Album
import com.zenora.music.domain.model.Artist
import com.zenora.music.domain.model.Playlist
import com.zenora.music.domain.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ChartsState {
    data object Idle : ChartsState
    data object Loading : ChartsState
    data class Success(val sections: List<YtSection>) : ChartsState
    data class Failed(val message: String) : ChartsState
}

@HiltViewModel
class DiscoverViewModel @Inject constructor(
    musicRepository: MusicRepository,
    playlistRepository: PlaylistRepository,
    private val ytMusicRepository: YtMusicRepository
) : ViewModel() {

    val genres: StateFlow<List<String>> = musicRepository.genres
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val artists: StateFlow<List<Artist>> = musicRepository.artists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val albums: StateFlow<List<Album>> = musicRepository.albums
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val newReleases: StateFlow<List<Track>> = musicRepository.recentlyAdded
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<Playlist>> = playlistRepository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _chartsState = MutableStateFlow<ChartsState>(ChartsState.Idle)
    val chartsState: StateFlow<ChartsState> = _chartsState.asStateFlow()

    private val _homeState = MutableStateFlow<ChartsState>(ChartsState.Idle)
    val homeState: StateFlow<ChartsState> = _homeState.asStateFlow()

    private val _moodsState = MutableStateFlow<ChartsState>(ChartsState.Idle)
    val moodsState: StateFlow<ChartsState> = _moodsState.asStateFlow()

    private var chartsLoaded = false
    private var homeLoaded = false
    private var moodsLoaded = false

    fun loadCharts(force: Boolean = false) {
        if (!force && chartsLoaded) return
        if (_chartsState.value is ChartsState.Loading) return
        viewModelScope.launch {
            _chartsState.value = ChartsState.Loading
            ytMusicRepository.charts()
                .onSuccess { page ->
                    chartsLoaded = true
                    val sections = buildList {
                        page.sections.forEach { if (it.items.isNotEmpty()) add(it) }
                        if (page.tracks.isNotEmpty()) add(YtSection("Trending now", page.tracks))
                    }
                    _chartsState.value = ChartsState.Success(sections)
                }
                .onFailure {
                    _chartsState.value = ChartsState.Failed(
                        it.message ?: "YouTube Music charts are unavailable"
                    )
                }
        }
    }

    /**
     * Editorial YouTube Music shelves. Charts are the guaranteed baseline;
     * this adds personalized/mood shelves when the endpoint answers.
     */
    fun loadHome(force: Boolean = false) {
        if (!force && homeLoaded) return
        if (_homeState.value is ChartsState.Loading) return
        viewModelScope.launch {
            _homeState.value = ChartsState.Loading
            ytMusicRepository.home()
                .onSuccess { page ->
                    homeLoaded = true
                    val sections = buildList {
                        page.sections.forEach { if (it.items.isNotEmpty()) add(it) }
                        if (page.tracks.isNotEmpty()) add(YtSection("For you", page.tracks))
                    }
                    _homeState.value = ChartsState.Success(sections)
                }
                .onFailure {
                    _homeState.value = ChartsState.Failed(
                        it.message ?: "YouTube Music home is unavailable"
                    )
                }
        }
    }

    /**
     * Mood and genre entry points from YouTube Music. Cards are playlists or
     * mixes, so tapping one browses it into the same internal queue as charts.
     */
    fun loadMoods(force: Boolean = false) {
        if (!force && moodsLoaded) return
        if (_moodsState.value is ChartsState.Loading) return
        viewModelScope.launch {
            _moodsState.value = ChartsState.Loading
            ytMusicRepository.moodsAndGenres()
                .onSuccess { page ->
                    moodsLoaded = true
                    val sections = buildList {
                        page.sections.forEach { if (it.items.isNotEmpty()) add(it) }
                        if (page.tracks.isNotEmpty()) add(YtSection("Moods & genres", page.tracks))
                    }
                    _moodsState.value = ChartsState.Success(sections)
                }
                .onFailure {
                    _moodsState.value = ChartsState.Failed(
                        it.message ?: "YouTube Music moods are unavailable"
                    )
                }
        }
    }

    fun saveTrack(item: YtItem) {
        viewModelScope.launch { ytMusicRepository.saveTrack(item) }
    }

    fun importPlaylist(item: YtItem) {
        viewModelScope.launch { ytMusicRepository.importPlaylist(item) }
    }
}
