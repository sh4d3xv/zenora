package com.zenora.music.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zenora.music.data.prefs.SettingsRepository
import com.zenora.music.data.remote.ytmusic.YtItem
import com.zenora.music.data.remote.ytmusic.YouTubePlaylistLinks
import com.zenora.music.data.remote.ytmusic.YtSearchPage
import com.zenora.music.data.repository.MusicRepository
import com.zenora.music.data.repository.PlaylistRepository
import com.zenora.music.data.repository.SpotifyPublicRepository
import com.zenora.music.data.repository.YtMusicRepository
import com.zenora.music.domain.model.Playlist
import com.zenora.music.domain.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SearchFilter(val label: String) {
    ALL("All"),
    TRACKS("Tracks"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    PLAYLISTS("Playlists")
}

sealed interface OnlineState {
    data object Idle : OnlineState
    data object Loading : OnlineState
    data class Ready(val page: YtSearchPage) : OnlineState
    data class Failed(val message: String) : OnlineState
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    musicRepository: MusicRepository,
    private val playlistRepository: PlaylistRepository,
    private val settingsRepository: SettingsRepository,
    private val ytMusicRepository: YtMusicRepository,
    private val spotifyPublicRepository: SpotifyPublicRepository
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _filter = MutableStateFlow(SearchFilter.ALL)
    val filter: StateFlow<SearchFilter> = _filter.asStateFlow()

    val history: StateFlow<List<String>> = settingsRepository.settings
        .map { it.searchHistory }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val results: StateFlow<List<Track>> = _query
        .debounce(250)
        .flatMapLatest { value ->
            if (value.trim().length < 2) flowOf(emptyList())
            else musicRepository.search(value.trim())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<Playlist>> = playlistRepository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _online = MutableStateFlow<OnlineState>(OnlineState.Idle)
    val online: StateFlow<OnlineState> = _online.asStateFlow()

    private val _spotifyMessage = MutableStateFlow<String?>(null)
    val spotifyMessage: StateFlow<String?> = _spotifyMessage.asStateFlow()

    fun setQuery(value: String) {
        _query.value = value
        if (value.isBlank()) _online.value = OnlineState.Idle
    }

    fun setFilter(value: SearchFilter) {
        _filter.value = value
    }

    fun submitQuery() {
        val value = _query.value.trim()
        if (value.length < 2) return
        viewModelScope.launch { settingsRepository.addSearchTerm(value) }
        when {
            value.contains("spotify", ignoreCase = true) -> importSpotifyLink(value)
            YouTubePlaylistLinks.playlistId(value) != null -> importYouTubePlaylist(value)
            else -> searchOnline(value)
        }
    }

    /** Imports a public YouTube / YouTube Music playlist pasted into search. */
    fun importYouTubePlaylist(link: String) {
        val browseId = YouTubePlaylistLinks.browseId(link) ?: return
        viewModelScope.launch {
            _spotifyMessage.value = "Importing YouTube playlist…"
            ytMusicRepository.importPlaylist(
                YtItem(
                    type = com.zenora.music.data.remote.ytmusic.YtItemType.PLAYLIST,
                    title = "YouTube playlist",
                    browseId = browseId
                )
            ).onSuccess { id ->
                val name = playlistRepository.get(id)?.name ?: "the playlist"
                _spotifyMessage.value = "Imported “$name” into your playlists"
            }.onFailure {
                _spotifyMessage.value = it.message ?: "Could not import the playlist"
            }
        }
    }

    fun searchOnline(query: String = _query.value) {
        val value = query.trim()
        if (value.length < 2 || value.contains("spotify", ignoreCase = true)) return
        if (_online.value is OnlineState.Loading) return
        viewModelScope.launch {
            _online.value = OnlineState.Loading
            ytMusicRepository.search(value)
                .onSuccess { _online.value = OnlineState.Ready(it) }
                .onFailure {
                    _online.value = OnlineState.Failed(
                        it.message ?: "YouTube Music search failed"
                    )
                }
        }
    }

    fun importSpotifyLink(link: String) {
        viewModelScope.launch {
            _spotifyMessage.value = "Reading Spotify link…"
            spotifyPublicRepository.resolve(link)
                .onSuccess { entity ->
                    spotifyPublicRepository.save(entity)
                        .onSuccess { _spotifyMessage.value = it }
                        .onFailure { _spotifyMessage.value = it.message ?: "Import failed" }
                }
                .onFailure { _spotifyMessage.value = it.message ?: "Invalid Spotify link" }
        }
    }

    fun saveRemote(item: YtItem) {
        viewModelScope.launch {
            ytMusicRepository.saveTrack(item)
                .onSuccess { _spotifyMessage.value = "Saved “${it.title}” to your library" }
                .onFailure { _spotifyMessage.value = it.message ?: "Could not save track" }
        }
    }

    fun importRemotePlaylist(item: YtItem) {
        viewModelScope.launch {
            ytMusicRepository.importPlaylist(item)
                .onSuccess { _spotifyMessage.value = "Playlist imported" }
                .onFailure { _spotifyMessage.value = it.message ?: "Import failed" }
        }
    }

    fun clearMessage() {
        _spotifyMessage.value = null
    }

    fun useHistoryTerm(term: String) {
        _query.value = term
        submitQuery()
    }

    fun clearHistory() {
        viewModelScope.launch { settingsRepository.clearSearchHistory() }
    }
}
