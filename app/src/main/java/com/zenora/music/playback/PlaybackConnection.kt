package com.zenora.music.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.zenora.music.data.local.dao.PlaybackStateDao
import com.zenora.music.data.local.entity.PlaybackStateEntity
import com.zenora.music.data.prefs.SettingsRepository
import com.zenora.music.data.repository.MusicRepository
import com.zenora.music.domain.model.Track
import com.zenora.music.domain.model.TrackSource
import com.zenora.music.domain.provider.ProviderType
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerUiState(
    val connected: Boolean = false,
    val current: Track? = null,
    val isPlaying: Boolean = false,
    /** True while ExoPlayer is resolving/filling its buffer, e.g. the first seconds of a stream. */
    val buffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val queue: List<Track> = emptyList(),
    val queueIndex: Int = -1,
    val sleepTimerEndsAt: Long? = null,
    val message: String? = null
) {
    val hasNext: Boolean get() = queue.isNotEmpty()
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

@Singleton
class PlaybackConnection @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
    private val settingsRepository: SettingsRepository,
    private val playbackStateDao: PlaybackStateDao,
    private val gson: Gson
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var sleepJob: Job? = null
    private var radioJob: Job? = null
    private var saveJob: Job? = null
    private var lastSavedPosition = -1L
    private var lastSavedAt = 0L

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying) persistThrottled()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncCurrentItem(recordPlay = reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
            persistThrottled()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update { it.copy(buffering = playbackState == Player.STATE_BUFFERING) }
            if (playbackState == Player.STATE_ENDED) {
                _state.update { it.copy(isPlaying = false) }
                maybeAutoRadio()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val reason = error.cause?.message ?: error.message ?: "unknown error"
            Log.w(TAG, "Playback failed: $reason", error)
            _state.update { it.copy(isPlaying = false, buffering = false) }
            // Keep it short: this sits above the player controls.
            postMessage("Playback failed. ${reason.take(120)}", holdMs = ERROR_HOLD_MS)
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffle = shuffleModeEnabled) }
            // Shuffle and repeat are part of the restored session even when
            // the playhead itself did not move.
            persistThrottled(force = true)
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.update { it.copy(repeatMode = repeatMode) }
            persistThrottled(force = true)
        }
    }

    init {
        connect()
        startProgressLoop()
    }

    private fun connect() {
        if (controllerFuture != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { mediaController ->
                    controller = mediaController
                    mediaController.addListener(listener)
                    _state.update { it.copy(connected = true) }
                    syncFromController()
                    restoreSession(mediaController)
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    private fun startProgressLoop() {
        scope.launch {
            while (isActive) {
                val mediaController = controller
                if (mediaController != null && mediaController.isPlaying) {
                    _state.update {
                        it.copy(
                            positionMs = mediaController.currentPosition.coerceAtLeast(0L),
                            durationMs = mediaController.duration.coerceAtLeast(0L),
                            bufferedMs = mediaController.bufferedPosition.coerceAtLeast(0L)
                        )
                    }
                }
                persistThrottled()
                delay(500)
            }
        }
    }

    fun playQueue(tracks: List<Track>, startIndex: Int) {
        // Never silently start a different song because the tapped row is
        // metadata-only. Its own message is clearer than a surprise queue jump.
        val selected = tracks.getOrNull(startIndex)
        if (selected != null && !selected.isPlayableInZenora()) {
            _state.update { it.copy(message = "This track is unavailable in ZENORA.") }
            return
        }
        val indexed = tracks.mapIndexedNotNull { index, track ->
            if (track.isPlayableInZenora()) index to track else null
        }
        if (indexed.isEmpty()) {
            _state.update { it.copy(message = "This track is unavailable in ZENORA.") }
            return
        }
        val selectedPosition = indexed.indexOfFirst { it.first == startIndex }.coerceAtLeast(0)
        val playable = indexed.map { it.second }
        val mediaController = controller
        if (mediaController == null) {
            _state.update { it.copy(message = "Player is still starting. Try again.") }
            return
        }

        val items = playable.map { it.toMediaItem() }
        _state.update {
            it.copy(
                queue = playable,
                queueIndex = selectedPosition,
                current = playable[selectedPosition],
                durationMs = playable[selectedPosition].durationMs,
                positionMs = 0L
            )
        }
        mediaController.setMediaItems(items, selectedPosition, 0L)
        mediaController.prepare()
        mediaController.play()
    }

    fun playTrack(track: Track) = playQueue(listOf(track), 0)

    /**
     * Queues a track right after the current item. When nothing is playing the
     * track starts immediately, which is what users expect from "Play next".
     */
    fun playNext(track: Track) {
        if (!track.isPlayableInZenora()) {
            _state.update { it.copy(message = "This track is unavailable in ZENORA.") }
            return
        }
        val mediaController = controller ?: return
        if (mediaController.mediaItemCount == 0) {
            playQueue(listOf(track), 0)
            return
        }
        val insertAt = (mediaController.currentMediaItemIndex + 1)
            .coerceIn(0, _state.value.queue.size)
        mediaController.addMediaItem(insertAt, track.toPlaybackMediaItem())
        val updated = _state.value.queue.toMutableList().apply { add(insertAt, track) }
        _state.update { it.copy(queue = updated, queueIndex = mediaController.currentMediaItemIndex) }
        postMessage("“${track.title}” plays next")
    }

    /** Appends one or more playable tracks to the end of the current queue. */
    fun addToQueue(tracks: List<Track>) {
        val playable = tracks.filter { it.isPlayableInZenora() }
        if (playable.isEmpty()) {
            _state.update { it.copy(message = "Nothing to add to the queue.") }
            return
        }
        val mediaController = controller ?: return
        mediaController.addMediaItems(playable.map { it.toPlaybackMediaItem() })
        _state.update { it.copy(queue = it.queue + playable) }
        postMessage(
            if (playable.size == 1) "“${playable.first().title}” added to queue"
            else "${playable.size} tracks added to queue"
        )
    }

    fun addToQueue(track: Track) = addToQueue(listOf(track))

    /**
     * Starts a local radio around [seed]: the seed first, then tracks sharing
     * its artist or genre. This never invents remote URLs; when the library has
     * no related material the user gets a clear message instead.
     */
    fun startRadio(seed: Track) {
        if (!seed.isPlayableInZenora()) {
            _state.update { it.copy(message = "This track is unavailable in ZENORA.") }
            return
        }
        scope.launch {
            val extras = runCatching {
                musicRepository.radioCandidates(seed, limit = 25)
            }.getOrDefault(emptyList())
            val playable = (listOf(seed) + extras).filter { it.isPlayableInZenora() }
            val mediaController = controller ?: return@launch
            _state.update {
                it.copy(
                    queue = playable,
                    queueIndex = 0,
                    current = playable.first(),
                    durationMs = playable.first().durationMs,
                    positionMs = 0L,
                    isPlaying = true,
                    buffering = true
                )
            }
            mediaController.setMediaItems(
                playable.map { it.toPlaybackMediaItem() },
                0,
                0L
            )
            mediaController.prepare()
            mediaController.play()
            postMessage(
                if (playable.size > 1) "Radio started from “${seed.title}”"
                else "Playing “${seed.title}” — no similar local tracks yet"
            )
        }
    }

    fun togglePlayPause() {
        val mediaController = controller ?: return
        if (mediaController.isPlaying) mediaController.pause() else mediaController.play()
    }

    fun next() {
        controller?.seekToNextMediaItem()
    }

    fun previous() {
        val mediaController = controller ?: return
        if (mediaController.currentPosition > 4_000L) {
            mediaController.seekTo(0L)
        } else {
            mediaController.seekToPreviousMediaItem()
        }
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
    }

    fun toggleShuffle() {
        val mediaController = controller ?: return
        mediaController.shuffleModeEnabled = !mediaController.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val mediaController = controller ?: return
        mediaController.repeatMode = when (mediaController.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun stop() {
        controller?.stop()
        controller?.clearMediaItems()
        _state.update { it.copy(current = null, isPlaying = false, positionMs = 0L, queue = emptyList()) }
        lastSavedPosition = -1L
        scope.launch(Dispatchers.IO) { runCatching { playbackStateDao.clear() } }
    }

    /**
     * Queue editing. The media controller owns the authoritative item list, so
     * every mutation goes through it and the UI copy is updated in step.
     */
    fun playQueueItem(index: Int) {
        val mediaController = controller ?: return
        if (index !in _state.value.queue.indices) return
        mediaController.seekToDefaultPosition(index)
        mediaController.play()
    }

    fun removeQueueItem(index: Int) {
        val mediaController = controller ?: return
        if (index !in _state.value.queue.indices) return
        mediaController.removeMediaItem(index)
        val updated = _state.value.queue.toMutableList().apply { removeAt(index) }
        if (updated.isEmpty()) {
            stop()
            return
        }
        _state.update { it.copy(queue = updated) }
        // Removing an item before the playhead shifts its index without a
        // media-item transition, so re-sync explicitly.
        syncCurrentItem(recordPlay = false)
    }

    fun moveQueueItem(from: Int, to: Int) {
        val mediaController = controller ?: return
        val queue = _state.value.queue
        if (from !in queue.indices || to !in queue.indices || from == to) return
        mediaController.moveMediaItem(from, to)
        val updated = queue.toMutableList().apply { add(to, removeAt(from)) }
        _state.update { it.copy(queue = updated, queueIndex = mediaController.currentMediaItemIndex) }
    }

    fun clearQueue() {
        val mediaController = controller ?: return
        mediaController.pause()
        mediaController.clearMediaItems()
        _state.update {
            it.copy(
                queue = emptyList(),
                queueIndex = -1,
                current = null,
                isPlaying = false,
                positionMs = 0L,
                durationMs = 0L
            )
        }
        lastSavedPosition = -1L
        scope.launch(Dispatchers.IO) { runCatching { playbackStateDao.clear() } }
    }

    /**
     * Sleep timer with a short volume fade so playback does not cut off
     * abruptly. Passing 0 cancels the timer and restores full volume.
     */
    fun setSleepTimer(minutes: Int, fadeOut: Boolean = true) {
        sleepJob?.cancel()
        if (minutes <= 0) {
            _state.update { it.copy(sleepTimerEndsAt = null) }
            runCatching { controller?.volume = 1f }
            return
        }
        val endsAt = System.currentTimeMillis() + minutes * 60_000L
        _state.update { it.copy(sleepTimerEndsAt = endsAt) }
        sleepJob = scope.launch {
            delay(minutes * 60_000L)
            if (fadeOut) fadeOutAndPause() else controller?.pause()
            _state.update { it.copy(sleepTimerEndsAt = null) }
        }
    }

    /**
     * Stops when the current song ends. The fade starts a few seconds early;
     * if the user skips to a new item the watcher follows that item instead of
     * pausing immediately.
     */
    fun setSleepAtEndOfTrack(fadeOut: Boolean = true) {
        sleepJob?.cancel()
        val mediaController = controller ?: return
        val startIndex = mediaController.currentMediaItemIndex
        val remaining = (mediaController.duration - mediaController.currentPosition)
            .coerceAtLeast(0L)
        _state.update {
            it.copy(sleepTimerEndsAt = System.currentTimeMillis() + remaining)
        }
        sleepJob = scope.launch {
            var index = startIndex
            while (isActive) {
                val current = controller ?: break
                if (current.currentMediaItemIndex != index) {
                    index = current.currentMediaItemIndex
                }
                val duration = current.duration
                if (duration <= 0L) {
                    delay(500)
                    continue
                }
                val remainingMs = duration - current.currentPosition
                if (remainingMs <= FADE_OUT_MS) {
                    if (fadeOut) fadeOutAndPause(remainingMs) else current.pause()
                    break
                }
                delay(500)
            }
            _state.update { it.copy(sleepTimerEndsAt = null) }
        }
    }

    private suspend fun fadeOutAndPause(durationMs: Long = FADE_OUT_MS) {
        val mediaController = controller ?: return
        val steps = 24
        val stepMs = (durationMs / steps).coerceAtLeast(50L)
        PlaybackBridge.sleepFadeActive = true
        try {
            for (step in steps downTo 1) {
                runCatching { mediaController.volume = step.toFloat() / steps }
                delay(stepMs)
            }
            runCatching { mediaController.pause() }
        } finally {
            runCatching { mediaController.volume = 1f }
            PlaybackBridge.sleepFadeActive = false
        }
    }

    fun clearMessage() {
        _state.update { it.copy(message = null) }
    }

    /** Surfaces a one-shot status in the mini/full player without changing the queue. */
    fun showMessage(text: String) {
        postMessage(text)
    }

    /** Shows [text] and remembers to clear it, so it cannot stick around forever. */
    private fun postMessage(text: String, holdMs: Long = MESSAGE_HOLD_MS) {
        _state.update { it.copy(message = text) }
        scope.launch {
            delay(holdMs)
            _state.update { if (it.message == text) it.copy(message = null) else it }
        }
    }

    /**
     * When the queue finishes and auto-radio is on, append more local tracks by
     * the same artist/genre. This is deliberately local-only: no stream URLs
     * are invented and nothing is fetched that the user cannot play.
     */
    private fun maybeAutoRadio() {
        if (radioJob?.isActive == true) return
        val mediaController = controller ?: return
        if (mediaController.repeatMode != Player.REPEAT_MODE_OFF) return
        val seed = _state.value.current ?: return
        radioJob = scope.launch {
            val enabled = runCatching { settingsRepository.settingsSnapshot().autoRadio }
                .getOrDefault(false)
            if (!enabled) return@launch
            val existing = _state.value.queue.map { it.id }.toSet()
            val extras = runCatching {
                musicRepository.radioCandidates(seed, limit = 15)
            }.getOrDefault(emptyList())
                .filter { it.id !in existing }
            if (extras.isEmpty()) return@launch
            val start = mediaController.mediaItemCount
            mediaController.addMediaItems(extras.map { it.toMediaItem() })
            mediaController.seekTo(start, 0L)
            mediaController.prepare()
            mediaController.play()
            _state.update {
                it.copy(
                    queue = it.queue + extras,
                    message = "Auto radio added ${extras.size} local tracks"
                )
            }
        }
    }

    /**
     * Restores the previous queue without auto-playing. Media3 restores the
     * position and prepares, so the user sees the last track where they left
     * it and only has to press play.
     */
    private fun restoreSession(mediaController: MediaController) {
        if (mediaController.mediaItemCount > 0) return
        scope.launch {
            val entity = runCatching { playbackStateDao.get() }.getOrNull() ?: return@launch
            if (entity.queueJson.isBlank()) return@launch
            val type = object : TypeToken<List<Track>>() {}.type
            val stored = runCatching { gson.fromJson<List<Track>>(entity.queueJson, type) }
                .getOrNull()
                .orEmpty()
            val kept = stored.mapIndexedNotNull { index, track ->
                if (track.isPlayableInZenora()) index to track else null
            }
            if (kept.isEmpty()) return@launch
            val tracks = kept.map { it.second }

            // The stored index pointed into the unfiltered queue. Map it onto
            // the surviving rows so a removed local file cannot shift playback
            // to the wrong song after a restart.
            val index = remapRestoredIndex(entity.queueIndex, kept.map { it.first })
            val position = entity.positionMs.coerceAtLeast(0L)
            mediaController.setMediaItems(tracks.map { it.toMediaItem() }, index, position)
            mediaController.shuffleModeEnabled = entity.shuffle
            mediaController.repeatMode = entity.repeatMode
            mediaController.prepare()
            lastSavedPosition = position
            _state.update {
                it.copy(
                    queue = tracks,
                    queueIndex = index,
                    current = tracks[index],
                    durationMs = tracks[index].durationMs,
                    positionMs = position,
                    shuffle = entity.shuffle,
                    repeatMode = entity.repeatMode
                )
            }
        }
    }

    /**
     * Saves at most once every five seconds, and only when the position moved.
     * [force] is used for queue-shape changes (shuffle, repeat) so they are not
     * lost just because the playhead has not advanced yet.
     */
    private fun persistThrottled(force: Boolean = false) {
        val current = _state.value
        if (current.queue.isEmpty()) return
        val now = System.currentTimeMillis()
        if (!force && now - lastSavedAt < SAVE_INTERVAL_MS) return
        if (!force && current.positionMs == lastSavedPosition) return
        lastSavedAt = now
        lastSavedPosition = current.positionMs
        persistState(current)
    }

    private fun persistState(state: PlayerUiState = _state.value) {
        if (state.queue.isEmpty()) return
        val json = runCatching { gson.toJson(state.queue) }.getOrNull() ?: return
        saveJob?.cancel()
        saveJob = scope.launch(Dispatchers.IO) {
            runCatching {
                playbackStateDao.save(
                    PlaybackStateEntity(
                        queueJson = json,
                        queueIndex = state.queueIndex.coerceAtLeast(0),
                        positionMs = state.positionMs.coerceAtLeast(0L),
                        shuffle = state.shuffle,
                        repeatMode = state.repeatMode,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    private fun syncFromController() {
        val mediaController = controller ?: return
        _state.update {
            it.copy(
                isPlaying = mediaController.isPlaying,
                shuffle = mediaController.shuffleModeEnabled,
                repeatMode = mediaController.repeatMode,
                positionMs = mediaController.currentPosition.coerceAtLeast(0L),
                durationMs = mediaController.duration.coerceAtLeast(0L),
                queueIndex = mediaController.currentMediaItemIndex
            )
        }
        syncCurrentItem(recordPlay = false)
    }

    private fun syncCurrentItem(recordPlay: Boolean) {
        val mediaController = controller ?: return
        val index = mediaController.currentMediaItemIndex
        val item = mediaController.currentMediaItem
        val known = _state.value.queue.getOrNull(index)
        val track = known ?: item?.toTrack()
        _state.update {
            it.copy(
                current = track,
                queueIndex = index,
                durationMs = track?.durationMs?.takeIf { d -> d > 0L }
                    ?: mediaController.duration.coerceAtLeast(0L),
                positionMs = mediaController.currentPosition.coerceAtLeast(0L)
            )
        }
        if (recordPlay && track != null) {
            scope.launch { musicRepository.recordPlay(track) }
        }
    }

    /**
     * A local track needs a real content URI; a YouTube track only needs its
     * upstream id, because the stream URL is minted on demand. Metadata-only
     * rows (for example Spotify imports) are never queued.
     */
    private fun Track.isPlayableInZenora(): Boolean =
        (playable && !uri.isNullOrBlank()) ||
            (resolvedProviderType == ProviderType.YOUTUBE &&
                !resolvedProviderId.isNullOrBlank())

    private fun Track.toMediaItem(): MediaItem = toPlaybackMediaItem()

    private fun MediaItem.toTrack(): Track? {
        val metadata = mediaMetadata
        val mediaId = mediaId
        val extras = metadata.extras
        val provider = ProviderType.fromId(extras?.getString(KEY_PROVIDER_TYPE))
            ?: ProviderType.fromTrackId(mediaId)
        val upstreamId = extras?.getString(KEY_PROVIDER_ID)
            ?: ProviderType.upstreamId(mediaId)
        val source = extras?.getString(KEY_SOURCE)
            ?.let { raw -> runCatching { TrackSource.valueOf(raw) }.getOrNull() }
            ?: provider.trackSource
        val localUri = localConfiguration?.uri?.toString()
        return Track(
            id = mediaId,
            title = metadata.title?.toString() ?: return null,
            artist = metadata.artist?.toString().orEmpty(),
            album = metadata.albumTitle?.toString().orEmpty(),
            durationMs = metadata.durationMs ?: extras?.getLong(KEY_DURATION) ?: 0L,
            uri = localUri ?: if (provider == ProviderType.YOUTUBE && !upstreamId.isNullOrBlank()) {
                YouTubeDataSourceFactory.placeholder(upstreamId)
            } else {
                null
            },
            artworkUri = metadata.artworkUri?.toString(),
            source = source,
            externalUrl = extras?.getString(KEY_EXTERNAL_URL),
            playable = true,
            dateAdded = 0L,
            trackNumber = 0,
            genre = null,
            providerId = upstreamId,
            providerType = provider
        )
    }

    private companion object {
        const val TAG = "ZenoraPlayback"
        const val MESSAGE_HOLD_MS = 4_000L
        const val ERROR_HOLD_MS = 8_000L
        const val SAVE_INTERVAL_MS = 5_000L
        const val FADE_OUT_MS = 8_000L
        const val KEY_PROVIDER_TYPE = "providerType"
        const val KEY_PROVIDER_ID = "providerId"
        const val KEY_SOURCE = "source"
        const val KEY_EXTERNAL_URL = "externalUrl"
        const val KEY_DURATION = "durationMs"
    }
}
