package com.zenora.music.ui.screens.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zenora.music.data.lyrics.LyricsRepository
import com.zenora.music.data.lyrics.LyricsResult
import com.zenora.music.data.lyrics.romanization.RomanizationRepository
import com.zenora.music.data.lyrics.translation.LyricsTranslationRepository
import com.zenora.music.data.prefs.SettingsRepository
import com.zenora.music.data.remote.ytmusic.StreamQualityPolicy
import com.zenora.music.data.remote.ytmusic.YtItem
import com.zenora.music.data.remote.ytmusic.YtItemType
import com.zenora.music.data.remote.ytmusic.YouTubeStreamResolver
import com.zenora.music.data.repository.MusicRepository
import com.zenora.music.data.repository.PlaylistRepository
import com.zenora.music.data.repository.YtMusicRepository
import com.zenora.music.domain.model.Track
import com.zenora.music.playback.PlaybackBridge
import com.zenora.music.playback.PlaybackConnection
import com.zenora.music.playback.PlayerUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val connection: PlaybackConnection,
    private val musicRepository: MusicRepository,
    private val playlistRepository: PlaylistRepository,
    private val ytMusicRepository: YtMusicRepository,
    private val streamResolver: YouTubeStreamResolver,
    private val qualityPolicy: StreamQualityPolicy,
    private val lyricsRepository: LyricsRepository,
    private val translationRepository: LyricsTranslationRepository,
    private val romanizationRepository: RomanizationRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val state: StateFlow<PlayerUiState> = connection.state

    val isFavorite: StateFlow<Boolean> = state
        .map { it.current?.id }
        .distinctUntilChanged()
        .flatMapLatest { id ->
            if (id == null) flowOf(false) else musicRepository.isFavorite(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val equalizer = PlaybackBridge.equalizerState
    val waveform = PlaybackBridge.waveform
    val visualizerRunning = PlaybackBridge.visualizerRunning
    val techStats = PlaybackBridge.techStats

    private val _lyrics = MutableStateFlow<LyricsUiState>(LyricsUiState.Idle)
    val lyrics: StateFlow<LyricsUiState> = _lyrics.asStateFlow()

    private val _translation = MutableStateFlow<LyricsTranslationUiState>(LyricsTranslationUiState.Idle)
    val translation: StateFlow<LyricsTranslationUiState> = _translation.asStateFlow()

    private val _romanization = MutableStateFlow<LyricsRomanizationUiState>(LyricsRomanizationUiState.Idle)
    val romanization: StateFlow<LyricsRomanizationUiState> = _romanization.asStateFlow()

    private var lyricsTrackId: String? = null

    init {
        viewModelScope.launch {
            state.map { it.current?.id }.distinctUntilChanged().collect { id ->
                if (id != lyricsTrackId) {
                    lyricsTrackId = id
                    _lyrics.value = LyricsUiState.Idle
                    _translation.value = LyricsTranslationUiState.Idle
                    _romanization.value = LyricsRomanizationUiState.Idle
                    if (id != null) loadLyrics()
                }
            }
        }
    }

    fun loadLyrics(refresh: Boolean = false) {
        val track = state.value.current ?: return
        if (!refresh && _lyrics.value is LyricsUiState.Loading) return
        viewModelScope.launch {
            _lyrics.value = LyricsUiState.Loading
            when (val result = lyricsRepository.load(track, refresh)) {
                is LyricsResult.Ready -> {
                    _lyrics.value = LyricsUiState.Ready(result.document)
                    romanizationRepository.cached(result.document.trackKey)?.let { cached ->
                        _romanization.value = LyricsRomanizationUiState.Ready(
                            byLine = cached.byLine,
                            plain = cached.plain
                        )
                    }
                }
                is LyricsResult.Unavailable ->
                    _lyrics.value = LyricsUiState.Unavailable(result.reason)
            }
        }
    }

    fun translateLyrics() {
        val current = _lyrics.value as? LyricsUiState.Ready ?: return
        if (_translation.value is LyricsTranslationUiState.Loading) return
        viewModelScope.launch {
            _translation.value = LyricsTranslationUiState.Loading
            val settings = settingsRepository.settingsSnapshot()
            val result = translationRepository.translate(
                document = current.document,
                provider = settings.translationProvider,
                targetLanguage = settings.translationTargetLanguage,
                model = settings.translationModel
            )
            _translation.value = result.fold(
                onSuccess = { translated ->
                    LyricsTranslationUiState.Ready(
                        byLine = translated.byLine,
                        plain = translated.plain,
                        providerLabel = translated.providerLabel,
                        targetLanguage = translated.targetLanguage
                    )
                },
                onFailure = { error ->
                    LyricsTranslationUiState.Error(
                        error.message ?: "Translation failed"
                    )
                }
            )
        }
    }

    fun clearTranslation() {
        _translation.value = LyricsTranslationUiState.Idle
    }

    fun romanizeLyrics() {
        val current = _lyrics.value as? LyricsUiState.Ready ?: return
        if (_romanization.value is LyricsRomanizationUiState.Loading) return
        viewModelScope.launch {
            _romanization.value = LyricsRomanizationUiState.Loading
            _romanization.value = romanizationRepository.romanize(current.document).fold(
                onSuccess = { romanized ->
                    LyricsRomanizationUiState.Ready(
                        byLine = romanized.byLine,
                        plain = romanized.plain
                    )
                },
                onFailure = { error ->
                    LyricsRomanizationUiState.Error(
                        error.message ?: "Romanization failed"
                    )
                }
            )
        }
    }

    fun clearRomanization() {
        _romanization.value = LyricsRomanizationUiState.Idle
    }

    fun shiftLyricsOffset(deltaMs: Long) {
        val current = _lyrics.value as? LyricsUiState.Ready ?: return
        val updated = current.document.copy(
            offsetMs = (current.document.offsetMs + deltaMs).coerceIn(-15_000L, 15_000L)
        )
        _lyrics.value = LyricsUiState.Ready(updated)
        _translation.value = LyricsTranslationUiState.Idle
        viewModelScope.launch {
            lyricsRepository.setOffset(updated.trackKey, updated.offsetMs)
        }
    }

    fun togglePlayPause() = connection.togglePlayPause()
    fun next() = connection.next()
    fun previous() = connection.previous()
    fun seekTo(positionMs: Long) = connection.seekTo(positionMs)
    fun toggleShuffle() = connection.toggleShuffle()
    fun cycleRepeat() = connection.cycleRepeat()
    fun stop() = connection.stop()
    fun setSleepTimer(minutes: Int, fadeOut: Boolean = true) =
        connection.setSleepTimer(minutes, fadeOut)
    fun setSleepAtEndOfTrack(fadeOut: Boolean = true) =
        connection.setSleepAtEndOfTrack(fadeOut)
    fun clearMessage() = connection.clearMessage()

    fun playQueue(tracks: List<com.zenora.music.domain.model.Track>, startIndex: Int) =
        connection.playQueue(tracks, startIndex)

    fun playQueueItem(index: Int) = connection.playQueueItem(index)
    fun removeQueueItem(index: Int) = connection.removeQueueItem(index)
    fun moveQueueItem(from: Int, to: Int) = connection.moveQueueItem(from, to)
    fun clearQueue() = connection.clearQueue()

    /**
     * Turns a catalogue item or section into an internal ZENORA queue.
     *
     * Direct video ids become YouTube provider tracks whose MediaItem URI is a
     * `zenora-yt://` placeholder resolved by Media3 at open time. Album and
     * playlist cards are browsed first so their tracks join the same queue.
     * Nothing here launches another app: an item with no resolvable stream
     * stays in ZENORA and reports an unavailable status instead.
     */
    fun playRemote(items: List<YtItem>, index: Int) {
        val selected = items.getOrNull(index) ?: return
        viewModelScope.launch {
            connection.showMessage("Starting “${selected.title}” in ZENORA…")
            val tracks: List<Track> = if (selected.videoId != null) {
                items.mapNotNull { ytMusicRepository.toTrack(it) }
            } else {
                selected.browseId
                    ?.takeIf {
                        selected.type == YtItemType.ALBUM ||
                            selected.type == YtItemType.PLAYLIST
                    }
                    ?.let { browseId ->
                        ytMusicRepository.browse(browseId).getOrNull()
                            ?.tracks
                            ?.mapNotNull { ytMusicRepository.toTrack(it) }
                            .orEmpty()
                    }
                    .orEmpty()
            }

            if (tracks.isEmpty()) {
                val message = "“${selected.title}” is unavailable to stream in ZENORA."
                connection.showMessage(message)
                return@launch
            }

            val start = if (selected.videoId != null) {
                tracks.indexOfFirst { it.providerId == selected.videoId }.coerceAtLeast(0)
            } else {
                0
            }
            connection.clearMessage()
            connection.playQueue(tracks, start)
            // Resolving a YouTube URL takes one to three seconds. Warm the
            // tracks that follow, so "next" starts instantly instead of waiting.
            streamResolver.prefetch(
                tracks.drop(start + 1).take(2).mapNotNull { it.providerId },
                maxBitrate = qualityPolicy.ceilingBitrate()
            )
        }
    }

    fun playRemote(item: YtItem) = playRemote(listOf(item), 0)

    fun toggleFavorite() {
        val track = state.value.current ?: return
        viewModelScope.launch { musicRepository.toggleFavorite(track) }
    }

    /** Snapshots the current queue into a brand-new local playlist. */
    fun saveQueueAsPlaylist(name: String, onDone: (String) -> Unit) {
        val tracks = state.value.queue.take(1000)
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            val id = playlistRepository.create(name)
            tracks.forEach { playlistRepository.addTrack(id, it.id) }
            onDone("Saved ${tracks.size} tracks to “$name”")
        }
    }

    fun setEqualizerEnabled(enabled: Boolean) = PlaybackBridge.setEqualizerEnabled(enabled)
    fun setBandLevel(band: Int, level: Short) = PlaybackBridge.setBandLevel(band, level)
    fun applyEqualizerPreset(name: String) = PlaybackBridge.applyPreset(name)
    fun startVisualizer() = PlaybackBridge.startVisualizer()
    fun stopVisualizer() = PlaybackBridge.stopVisualizer()
}
