package com.zenora.music.data.repository

import com.zenora.music.data.local.dao.FavoriteDao
import com.zenora.music.data.local.dao.HistoryDao
import com.zenora.music.data.local.dao.PlaylistDao
import com.zenora.music.data.local.dao.TrackDao
import com.zenora.music.data.local.entity.FavoriteEntity
import com.zenora.music.data.local.entity.HistoryEntity
import com.zenora.music.data.local.toDomain
import com.zenora.music.data.local.toEntity
import com.zenora.music.data.local.toHistoryEntry
import com.zenora.music.data.media.LocalMusicScanner
import com.zenora.music.domain.model.Album
import com.zenora.music.domain.model.Artist
import com.zenora.music.domain.model.HistoryEntry
import com.zenora.music.domain.model.ListeningStats
import com.zenora.music.domain.model.TopArtist
import com.zenora.music.domain.model.TopTrack
import com.zenora.music.domain.model.Track
import com.zenora.music.domain.replay.ReplayAggregator
import com.zenora.music.domain.replay.ReplayPeriod
import com.zenora.music.domain.replay.ReplayPeriods
import com.zenora.music.domain.replay.ReplaySummary
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Singleton
class MusicRepository @Inject constructor(
    private val trackDao: TrackDao,
    private val favoriteDao: FavoriteDao,
    private val historyDao: HistoryDao,
    private val playlistDao: PlaylistDao,
    private val scanner: LocalMusicScanner
) {
    val localTracks: Flow<List<Track>> =
        trackDao.observeLocalTracks().map { rows -> rows.map { it.toDomain() } }

    val allTracks: Flow<List<Track>> =
        trackDao.observeAllTracks().map { rows -> rows.map { it.toDomain() } }

    val favorites: Flow<List<Track>> =
        favoriteDao.observeFavoriteTracks().map { rows -> rows.map { it.toDomain() } }

    val albums: Flow<List<Album>> =
        trackDao.observeAlbums().map { rows -> rows.map { it.toDomain() } }

    val artists: Flow<List<Artist>> =
        trackDao.observeArtists().map { rows -> rows.map { it.toDomain() } }

    val genres: Flow<List<String>> = trackDao.observeGenres()

    val recentlyAdded: Flow<List<Track>> =
        trackDao.observeRecentlyAdded(20).map { rows -> rows.map { it.toDomain() } }

    val recentlyPlayed: Flow<List<Track>> =
        historyDao.observeRecentlyPlayed(20).map { rows -> rows.map { it.toDomain() } }

    /** Full play log, newest first, for the History screen. */
    val history: Flow<List<HistoryEntry>> =
        historyDao.observeHistory(500).map { rows -> rows.map { it.toHistoryEntry() } }

    /**
     * Favorites that have not been played for [days]; never-played favorites are
     * dated by when they were saved. The cutoff is evaluated when the Flow is
     * built (screen open), which is precise enough for a 30-day window.
     */
    fun forgottenFavorites(days: Int = 30, limit: Int = 20): Flow<List<Track>> {
        val cutoff = System.currentTimeMillis() - days.coerceAtLeast(1) * 86_400_000L
        return trackDao.observeForgottenFavorites(cutoff, limit)
            .map { rows -> rows.map { it.toDomain() } }
    }

    val topTracks: Flow<List<TopTrack>> =
        historyDao.observeTopTracks(10).map { rows -> rows.map { it.toDomain() } }

    val topArtists: Flow<List<TopArtist>> =
        historyDao.observeTopArtists(10).map { rows -> rows.map { it.toDomain() } }

    /** Listening recap for one period, recomputed from the play log. */
    fun replay(period: ReplayPeriod): Flow<ReplaySummary> {
        val range = ReplayPeriods.range(period, System.currentTimeMillis())
        return historyDao.observeReplayRows(range.first, range.last)
            .map { rows -> ReplayAggregator.summarize(rows) }
    }

    val localCount: Flow<Int> = trackDao.observeLocalCount()

    val stats: Flow<ListeningStats> = combine(
        historyDao.observePlayCount(),
        historyDao.observeListeningMs(),
        trackDao.observeLocalCount(),
        favoriteDao.observeFavoriteCount(),
        playlistDao.observeSummaries().map { it.size }
    ) { plays, listeningMs, local, favorites, playlists ->
        ListeningStats(
            totalPlays = plays,
            listeningMs = listeningMs,
            localTracks = local,
            favorites = favorites,
            playlists = playlists
        )
    }

    /** Clears the play log only; tracks, favorites and playlists are untouched. */
    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        historyDao.clearHistory()
    }

    fun search(query: String): Flow<List<Track>> =
        trackDao.search(query).map { rows -> rows.map { it.toDomain() } }

    fun albumTracks(album: String): Flow<List<Track>> =
        trackDao.observeAlbumTracks(album).map { rows -> rows.map { it.toDomain() } }

    fun artistTracks(artist: String): Flow<List<Track>> =
        trackDao.observeArtistTracks(artist).map { rows -> rows.map { it.toDomain() } }

    fun genreTracks(genre: String): Flow<List<Track>> =
        trackDao.observeLocalByGenre(genre).map { rows -> rows.map { it.toDomain() } }

    fun isFavorite(trackId: String): Flow<Boolean> = favoriteDao.observeIsFavorite(trackId)

    suspend fun refreshLibrary(): Result<Int> = runCatching {
        val scanned = scanner.scan()
        trackDao.upsertAll(scanned)
        if (scanned.isNotEmpty()) {
            trackDao.deleteLocalNotIn(scanned.map { it.id })
        }
        scanned.size
    }

    suspend fun toggleFavorite(track: Track) {
        // Favorites and history join the tracks table. A catalogue or streamed
        // track has to exist there first, otherwise it is saved but never shown.
        ensureTrackRow(track)
        if (favoriteDao.isFavorite(track.id)) {
            favoriteDao.remove(track.id)
        } else {
            favoriteDao.add(FavoriteEntity(track.id, System.currentTimeMillis()))
        }
    }

    suspend fun addFavorite(trackId: String) {
        favoriteDao.add(FavoriteEntity(trackId, System.currentTimeMillis()))
    }

    suspend fun removeFavorite(trackId: String) {
        favoriteDao.remove(trackId)
    }

    suspend fun recordPlay(track: Track) {
        ensureTrackRow(track)
        historyDao.insert(HistoryEntity(trackId = track.id, playedAt = System.currentTimeMillis()))
    }

    /**
     * Inserts a row only when the track is not in the library yet, so a play or
     * a favorite of a streamed track does not overwrite richer local metadata
     * (dateAdded, artwork, album) with the copy that came from a MediaItem.
     */
    private suspend fun ensureTrackRow(track: Track) {
        if (trackDao.getById(track.id) == null) {
            trackDao.upsertAll(listOf(track.toEntity()))
        }
    }

    suspend fun getTrack(id: String): Track? = trackDao.getById(id)?.toDomain()

    suspend fun randomTracks(limit: Int): List<Track> =
        trackDao.random(limit).map { it.toDomain() }

    /** Load-once library mix for the Quick picks shelf. */
    suspend fun quickPicks(limit: Int = 16): List<Track> =
        trackDao.quickPickCandidates(limit.coerceIn(1, 50)).map { it.toDomain() }

    /**
     * Local-only radio: extend the queue with tracks sharing the seed artist or
     * genre. No network, no invented recommendations.
     */
    suspend fun radioCandidates(seed: Track, limit: Int): List<Track> =
        trackDao.radioCandidates(
            excludeId = seed.id,
            artist = seed.artist,
            genre = seed.genre,
            limit = limit.coerceIn(1, 50)
        ).map { it.toDomain() }
}
