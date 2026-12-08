package com.zenora.music.playback

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.ControllerInfo
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.zenora.music.R
import com.zenora.music.data.audio.AutoEqProfile
import com.zenora.music.data.prefs.SettingsRepository
import com.zenora.music.data.repository.MusicRepository
import com.zenora.music.data.repository.PlaylistRepository
import com.zenora.music.data.remote.ytmusic.StreamQualityPolicy
import com.zenora.music.domain.model.Track
import com.zenora.music.domain.provider.ProviderType
import com.zenora.music.widget.MusicWidgetProvider
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * One Media3 session for both the phone UI and Android Auto / Assistant.
 *
 * The phone UI connects through [PlaybackConnection]. Cars and voice
 * assistants browse the same Room library through the MediaLibraryService
 * tree, and the shared MediaItem mapper keeps provider hints intact, so a
 * YouTube track started from the car still goes through the stream resolver.
 */
@AndroidEntryPoint
class PlaybackService : MediaLibraryService() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var youTubeDataSourceFactory: YouTubeDataSourceFactory

    @Inject
    lateinit var musicRepository: MusicRepository

    @Inject
    lateinit var playlistRepository: PlaylistRepository

    @Inject
    lateinit var streamQualityPolicy: StreamQualityPolicy

    private var mediaSession: MediaLibrarySession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var settingsJob: Job? = null
    private var appliedAutoEqText: String? = null
    private var fadeController: SmoothFadeController? = null

    @Volatile
    private var crossfadeSeconds: Int = 0

    @Volatile
    private var gaplessCrossfade: Boolean = true

    @Volatile
    private var pauseOnMuteEnabled: Boolean = false

    @Volatile
    private var skipOnErrorEnabled: Boolean = false

    private val pauseOnMuteGate = PauseOnMuteGate()

    private val failureSkipPolicy = FailureSkipPolicy()

    private val audioManager: AudioManager? by lazy {
        getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    private val volumeMuteObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            handleVolumeChange()
        }
    }

    private val libraryCallback = object : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(rootItem(), params))

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> = libraryFuture {
            val item = itemFor(mediaId)
            if (item != null) {
                LibraryResult.ofItem(item, null)
            } else {
                LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
            }
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = libraryFuture {
            val children = childrenOf(parentId).page(page, pageSize)
            LibraryResult.ofItemList(children, params)
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> =
            Futures.immediateFuture(LibraryResult.ofVoid(params))

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = libraryFuture {
            val matches = musicRepository.search(query).first()
                .playableOnly()
                .map { it.toPlaybackMediaItem() }
                .page(page, pageSize)
            LibraryResult.ofItemList(matches, params)
        }

        override fun onAddMediaItems(
            session: MediaSession,
            controller: ControllerInfo,
            mediaItems: List<MediaItem>
        ): ListenableFuture<List<MediaItem>> = itemsFuture {
            mediaItems.flatMap { expand(it) }
        }
    }

    override fun onCreate() {
        super.onCreate()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(youTubeDataSourceFactory.create())
            )
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

        // Volume changes are a system setting. A content observer avoids a
        // protected-broadcast registration and works on every supported API.
        pauseOnMuteGate.reset(currentMuted())
        contentResolver.registerContentObserver(
            Settings.System.CONTENT_URI,
            true,
            volumeMuteObserver
        )

        settingsJob = scope.launch {
            settingsRepository.settings.collect { appSettings ->
                player.setPlaybackParameters(
                    PlaybackParameters(appSettings.playbackSpeed, appSettings.playbackPitch)
                )
                player.skipSilenceEnabled = appSettings.skipSilence
                pauseOnMuteEnabled = appSettings.pauseOnMute
                if (!pauseOnMuteEnabled) {
                    pauseOnMuteGate.cancelResume()
                }
                skipOnErrorEnabled = appSettings.skipOnError
                crossfadeSeconds = appSettings.crossfadeSeconds
                gaplessCrossfade = appSettings.crossfadeGapless
                streamQualityPolicy.settings = appSettings
                if (appSettings.autoEqProfileText != appliedAutoEqText) {
                    appliedAutoEqText = appSettings.autoEqProfileText
                    val profile = appSettings.autoEqProfileText
                        .takeIf { it.isNotBlank() }
                        ?.let { AutoEqProfile.parse(it, appSettings.autoEqProfileName) }
                        ?.takeIf { AutoEqProfile.isUsable(it) }
                    PlaybackBridge.setAutoEqProfile(profile)
                }
            }
        }

        fadeController = SmoothFadeController(
            player = player,
            scope = scope,
            fadeSeconds = { crossfadeSeconds },
            gaplessEnabled = { gaplessCrossfade }
        ).also { it.start() }

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                PlaybackBridge.onAudioSessionChanged(audioSessionId)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) pauseOnMuteGate.cancelResume()
            }

            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                publishTechStats(player)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                publishTechStats(player)
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!skipOnErrorEnabled) return
                // Only continue an active session; a paused queue that fails
                // should stay on the failed item so the user can retry it.
                if (!player.playWhenReady || !player.hasNextMediaItem()) return
                // Bound the skip run: three broken files in a row stop the
                // queue instead of silently walking through the whole list.
                if (!failureSkipPolicy.onError(player.currentPosition)) {
                    player.pause()
                    return
                }
                player.seekToNextMediaItem()
                player.prepare()
                player.play()
            }

            override fun onMediaItemTransition(
                mediaItem: MediaItem?,
                reason: Int
            ) {
                // A deliberate pick starts a fresh skip budget.
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) {
                    failureSkipPolicy.reset()
                }
            }

            override fun onEvents(player: Player, events: Player.Events) {
                publishTechStats(player)
                MusicWidgetProvider.publish(this@PlaybackService, player)
            }
        })

        mediaSession = MediaLibrarySession.Builder(this, player, libraryCallback)
            .setSessionActivity(
                android.app.PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, com.zenora.music.MainActivity::class.java),
                    android.app.PendingIntent.FLAG_IMMUTABLE or
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            .build()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this).build()
        notificationProvider.setSmallIcon(R.drawable.ic_notification)
        setMediaNotificationProvider(notificationProvider)
    }

    override fun onGetSession(controllerInfo: ControllerInfo): MediaLibrarySession? = mediaSession

    private fun currentMuted(): Boolean {
        val audio = audioManager ?: return false
        return audio.isStreamMute(AudioManager.STREAM_MUSIC) ||
            audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
    }

    /**
     * Pause when the user mutes the media stream, and resume only if ZENORA was
     * the one that paused. Manually pausing while muted never auto-resumes.
     */
    private fun handleVolumeChange() {
        val muted = currentMuted()
        val player = mediaSession?.player ?: return
        when (pauseOnMuteGate.onVolumeChanged(muted, pauseOnMuteEnabled, player.isPlaying)) {
            VolumeAction.PAUSE -> player.pause()
            VolumeAction.RESUME -> player.play()
            VolumeAction.NONE -> Unit
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        settingsJob?.cancel()
        runCatching { contentResolver.unregisterContentObserver(volumeMuteObserver) }
        fadeController?.release()
        fadeController = null
        scope.cancel()
        PlaybackBridge.release()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    private fun rootItem(): MediaItem = browsableMediaItem(ROOT_ID, "ZENORA", "Your library")

    private suspend fun itemFor(mediaId: String): MediaItem? = when {
        mediaId == ROOT_ID -> rootItem()
        mediaId == SONGS_ID -> browsableMediaItem(SONGS_ID, "Songs", "Local library")
        mediaId == FAVORITES_ID -> browsableMediaItem(FAVORITES_ID, "Favorites")
        mediaId == PLAYLISTS_ID -> browsableMediaItem(PLAYLISTS_ID, "Playlists")
        mediaId == ARTISTS_ID -> browsableMediaItem(ARTISTS_ID, "Artists")
        mediaId == ALBUMS_ID -> browsableMediaItem(ALBUMS_ID, "Albums")
        mediaId == RECENT_ID -> browsableMediaItem(RECENT_ID, "Recently played")
        mediaId.startsWith(PLAYLIST_PREFIX) -> {
            val id = mediaId.removePrefix(PLAYLIST_PREFIX).toLongOrNull()
            val playlist = id?.let { playlistRepository.get(it) }
            playlist?.let { browsableMediaItem(mediaId, it.name, "Playlist") }
        }
        mediaId.startsWith(ARTIST_PREFIX) ->
            browsableMediaItem(mediaId, mediaId.removePrefix(ARTIST_PREFIX), "Artist")
        mediaId.startsWith(ALBUM_PREFIX) ->
            browsableMediaItem(mediaId, mediaId.removePrefix(ALBUM_PREFIX), "Album")
        else -> musicRepository.getTrack(mediaId)?.takeIf { it.isPlayable() }?.toPlaybackMediaItem()
    }

    private suspend fun childrenOf(parentId: String): List<MediaItem> = when {
        parentId == ROOT_ID -> listOf(
            browsableMediaItem(SONGS_ID, "Songs", "Local library"),
            browsableMediaItem(FAVORITES_ID, "Favorites"),
            browsableMediaItem(PLAYLISTS_ID, "Playlists"),
            browsableMediaItem(ARTISTS_ID, "Artists"),
            browsableMediaItem(ALBUMS_ID, "Albums"),
            browsableMediaItem(RECENT_ID, "Recently played")
        )
        parentId == SONGS_ID -> musicRepository.localTracks.first().playableOnly()
            .map { it.toPlaybackMediaItem() }
        parentId == FAVORITES_ID -> musicRepository.favorites.first().playableOnly()
            .map { it.toPlaybackMediaItem() }
        parentId == RECENT_ID -> musicRepository.recentlyPlayed.first().playableOnly()
            .map { it.toPlaybackMediaItem() }
        parentId == PLAYLISTS_ID -> playlistRepository.playlists.first().map { playlist ->
            browsableMediaItem(
                mediaId = "${PLAYLIST_PREFIX}${playlist.id}",
                title = playlist.name,
                subtitle = "${playlist.trackCount} tracks"
            )
        }
        parentId.startsWith(PLAYLIST_PREFIX) -> {
            val id = parentId.removePrefix(PLAYLIST_PREFIX).toLongOrNull()
            if (id == null) emptyList()
            else playlistRepository.tracks(id).first().playableOnly()
                .map { it.toPlaybackMediaItem() }
        }
        parentId == ARTISTS_ID -> musicRepository.artists.first().map { artist ->
            browsableMediaItem(
                mediaId = "$ARTIST_PREFIX${artist.name}",
                title = artist.name,
                subtitle = "${artist.trackCount} tracks"
            )
        }
        parentId.startsWith(ARTIST_PREFIX) -> {
            val name = parentId.removePrefix(ARTIST_PREFIX)
            musicRepository.artistTracks(name).first().playableOnly()
                .map { it.toPlaybackMediaItem() }
        }
        parentId == ALBUMS_ID -> musicRepository.albums.first().map { album ->
            browsableMediaItem(
                mediaId = "$ALBUM_PREFIX${album.name}",
                title = album.name,
                subtitle = album.artist
            )
        }
        parentId.startsWith(ALBUM_PREFIX) -> {
            val name = parentId.removePrefix(ALBUM_PREFIX)
            musicRepository.albumTracks(name).first().playableOnly()
                .map { it.toPlaybackMediaItem() }
        }
        else -> emptyList()
    }

    private suspend fun expand(item: MediaItem): List<MediaItem> {
        val id = item.mediaId
        val tracks: List<Track> = when {
            id.startsWith(PLAYLIST_PREFIX) -> {
                val playlistId = id.removePrefix(PLAYLIST_PREFIX).toLongOrNull()
                if (playlistId == null) emptyList()
                else playlistRepository.tracks(playlistId).first()
            }
            id.startsWith(ARTIST_PREFIX) ->
                musicRepository.artistTracks(id.removePrefix(ARTIST_PREFIX)).first()
            id.startsWith(ALBUM_PREFIX) ->
                musicRepository.albumTracks(id.removePrefix(ALBUM_PREFIX)).first()
            id == SONGS_ID -> musicRepository.localTracks.first()
            id == FAVORITES_ID -> musicRepository.favorites.first()
            id == RECENT_ID -> musicRepository.recentlyPlayed.first()
            else -> return listOf(item)
        }
        val expanded = tracks.playableOnly().map { it.toPlaybackMediaItem() }
        return expanded.ifEmpty { listOf(item) }
    }

    private fun Track.isPlayable(): Boolean =
        playable || uri != null || resolvedProviderType == ProviderType.YOUTUBE

    private fun publishTechStats(player: Player) {
        val group = player.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO }
        val format = group?.let { runCatching { it.getTrackFormat(0) }.getOrNull() }
        val stats = PlaybackTechStats(
            available = format != null,
            mimeType = format?.sampleMimeType ?: format?.containerMimeType.orEmpty(),
            codec = format?.codecs.orEmpty(),
            bitrateKbps = ((format?.bitrate ?: 0) / 1000).coerceAtLeast(0),
            sampleRateHz = format?.sampleRate ?: 0,
            channelCount = format?.channelCount ?: 0,
            bufferedMs = player.bufferedPosition.coerceAtLeast(0L)
        )
        if (stats != PlaybackBridge.techStats.value) {
            PlaybackBridge.publishTechStats(stats)
        }
    }

    private fun List<Track>.playableOnly(): List<Track> = filter { it.isPlayable() }

    private fun <T> List<T>.page(page: Int, pageSize: Int): List<T> {
        if (pageSize <= 0 || pageSize == Int.MAX_VALUE) return this
        val from = page.toLong() * pageSize
        if (from >= size) return emptyList()
        val to = (from + pageSize).coerceAtMost(size.toLong())
        return subList(from.toInt(), to.toInt())
    }

    private fun <T> libraryFuture(block: suspend () -> LibraryResult<T>): ListenableFuture<LibraryResult<T>> {
        val future = SettableFuture.create<LibraryResult<T>>()
        scope.launch {
            val result: LibraryResult<T> = try {
                block()
            } catch (t: Throwable) {
                @Suppress("UNCHECKED_CAST")
                (LibraryResult.ofError<Any>(LibraryResult.RESULT_ERROR_UNKNOWN) as LibraryResult<T>)
            }
            future.set(result)
        }
        return future
    }

    private fun itemsFuture(block: suspend () -> List<MediaItem>): ListenableFuture<List<MediaItem>> {
        val future = SettableFuture.create<List<MediaItem>>()
        scope.launch {
            future.set(runCatching { block() }.getOrElse { emptyList() })
        }
        return future
    }

    private companion object {
        const val ROOT_ID = "root"
        const val SONGS_ID = "songs"
        const val FAVORITES_ID = "favorites"
        const val PLAYLISTS_ID = "playlists"
        const val ARTISTS_ID = "artists"
        const val ALBUMS_ID = "albums"
        const val RECENT_ID = "recent"
        const val PLAYLIST_PREFIX = "playlist:"
        const val ARTIST_PREFIX = "artist:"
        const val ALBUM_PREFIX = "album:"
    }
}
