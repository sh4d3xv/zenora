package com.zenora.music.ui.screens.library

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zenora.music.data.repository.MusicRepository
import com.zenora.music.data.repository.PlaylistRepository
import com.zenora.music.domain.ScanState
import com.zenora.music.domain.model.Album
import com.zenora.music.domain.model.Artist
import com.zenora.music.domain.model.Playlist
import com.zenora.music.domain.model.Track
import com.zenora.music.domain.model.TrackSource
import com.zenora.music.util.hasAudioPermission
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val musicRepository: MusicRepository,
    private val playlistRepository: PlaylistRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    val tracks: StateFlow<List<Track>> = musicRepository.localTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val albums: StateFlow<List<Album>> = musicRepository.albums
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val artists: StateFlow<List<Artist>> = musicRepository.artists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favorites: StateFlow<List<Track>> = musicRepository.favorites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val playlists: StateFlow<List<Playlist>> = playlistRepository.playlists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val imported: StateFlow<List<Track>> = musicRepository.allTracks
        .map { list -> list.filter { it.source != TrackSource.LOCAL } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _scanState = MutableStateFlow<ScanState>(ScanState.Idle)
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    val hasPermission: Boolean get() = context.hasAudioPermission()

    fun scan() {
        if (!context.hasAudioPermission()) {
            _scanState.value = ScanState.Failed("Storage permission is required to scan music.")
            return
        }
        viewModelScope.launch {
            _scanState.value = ScanState.Scanning
            musicRepository.refreshLibrary()
                .onSuccess { _scanState.value = ScanState.Done(it) }
                .onFailure { _scanState.value = ScanState.Failed(it.message ?: "Library scan failed") }
        }
    }

    fun createPlaylist(name: String, onCreated: (Long) -> Unit) {
        viewModelScope.launch {
            val id = playlistRepository.create(name)
            onCreated(id)
        }
    }

    fun deletePlaylist(id: Long) {
        viewModelScope.launch { playlistRepository.delete(id) }
    }

    fun addToPlaylist(playlistId: Long, trackId: String) {
        viewModelScope.launch { playlistRepository.addTrack(playlistId, trackId) }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch { musicRepository.toggleFavorite(track) }
    }
}
