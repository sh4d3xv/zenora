package com.zenora.music.ui.screens.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zenora.music.data.repository.MusicRepository
import com.zenora.music.data.repository.PlaylistRepository
import com.zenora.music.domain.model.Track
import com.zenora.music.playback.PlaybackConnection
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class PlaylistDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val playlistRepository: PlaylistRepository,
    private val musicRepository: MusicRepository,
    private val connection: PlaybackConnection
) : ViewModel() {

    val playlistId: Long = savedStateHandle.get<Long>("playlistId") ?: -1L

    val tracks: StateFlow<List<Track>> = playlistRepository.tracks(playlistId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val name: StateFlow<String> = playlistRepository.playlists
        .map { list -> list.firstOrNull { it.id == playlistId }?.name ?: "Playlist" }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "Playlist")

    fun play(startIndex: Int) {
        connection.playQueue(tracks.value, startIndex)
    }

    fun removeTrack(trackId: String) {
        viewModelScope.launch { playlistRepository.removeTrack(playlistId, trackId) }
    }

    fun moveTrack(from: Int, to: Int) {
        viewModelScope.launch { playlistRepository.moveTrack(playlistId, from, to) }
    }

    fun rename(newName: String) {
        viewModelScope.launch {
            playlistRepository.rename(playlistId, newName, null)
        }
    }

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            playlistRepository.delete(playlistId)
            onDeleted()
        }
    }

    fun toggleFavorite(track: Track) {
        viewModelScope.launch { musicRepository.toggleFavorite(track) }
    }
}

@HiltViewModel
class AlbumDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    musicRepository: MusicRepository,
    private val connection: PlaybackConnection
) : ViewModel() {

    val album: String = savedStateHandle.get<String>("album").orEmpty()

    val tracks: StateFlow<List<Track>> = musicRepository.albumTracks(album)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun play(startIndex: Int) {
        connection.playQueue(tracks.value, startIndex)
    }
}

@HiltViewModel
class ArtistDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    musicRepository: MusicRepository,
    private val connection: PlaybackConnection
) : ViewModel() {

    val artist: String = savedStateHandle.get<String>("artist").orEmpty()

    val tracks: StateFlow<List<Track>> = musicRepository.artistTracks(artist)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun play(startIndex: Int) {
        connection.playQueue(tracks.value, startIndex)
    }
}

@HiltViewModel
class GenreDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    musicRepository: MusicRepository,
    private val connection: PlaybackConnection
) : ViewModel() {

    val genre: String = savedStateHandle.get<String>("genre").orEmpty()

    val tracks: StateFlow<List<Track>> = musicRepository.genreTracks(genre)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun play(startIndex: Int) {
        connection.playQueue(tracks.value, startIndex)
    }
}
