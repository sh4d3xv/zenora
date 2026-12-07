package com.zenora.music.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.zenora.music.data.local.entity.AlbumSummary
import com.zenora.music.data.local.entity.ArtistSummary
import com.zenora.music.data.local.entity.FavoriteEntity
import com.zenora.music.data.local.entity.HistoryEntity
import com.zenora.music.data.local.entity.PlaylistEntity
import com.zenora.music.data.local.entity.PlaylistSummary
import com.zenora.music.data.local.entity.PlaylistTrackEntity
import com.zenora.music.data.local.entity.HistoryTrackRow
import com.zenora.music.data.local.entity.ReplayPlayRow
import com.zenora.music.data.local.entity.TopArtistRow
import com.zenora.music.data.local.entity.TopTrackRow
import com.zenora.music.data.local.entity.TrackEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {

    @Query("SELECT * FROM tracks WHERE playable = 1 ORDER BY title COLLATE NOCASE")
    fun observeLocalTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks ORDER BY title COLLATE NOCASE")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query(
        """
        SELECT * FROM tracks
        WHERE title LIKE '%' || :query || '%'
           OR artist LIKE '%' || :query || '%'
           OR album LIKE '%' || :query || '%'
        ORDER BY title COLLATE NOCASE
        LIMIT 100
        """
    )
    fun search(query: String): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TrackEntity?

    @Query(
        """
        SELECT * FROM tracks
        WHERE title = :title COLLATE NOCASE AND artist = :artist COLLATE NOCASE
        LIMIT 1
        """
    )
    suspend fun findMatch(title: String, artist: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE uri = :location OR externalUrl = :location LIMIT 1")
    suspend fun findByLocation(location: String): TrackEntity?

    /**
     * A YouTube row imported from another client is matched by its video id,
     * which is stored either in providerId or inside the external URL.
     */
    @Query(
        """
        SELECT * FROM tracks
        WHERE providerId = :videoId
           OR externalUrl LIKE '%' || :videoId || '%'
           OR uri LIKE '%' || :videoId || '%'
        LIMIT 1
        """
    )
    suspend fun findByVideoId(videoId: String): TrackEntity?


    @Query("SELECT * FROM tracks WHERE title = :title COLLATE NOCASE ORDER BY artist LIMIT 1")
    suspend fun findByTitle(title: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE playable = 1 ORDER BY dateAdded DESC LIMIT :limit")
    fun observeRecentlyAdded(limit: Int): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE playable = 1 ORDER BY RANDOM() LIMIT :limit")
    suspend fun random(limit: Int): List<TrackEntity>

    /**
     * Quick Picks: a fresh, deterministic-at-load library mix that prefers
     * favorites but still surfaces deep cuts. Randomised once per refresh so
     * the shelf does not reshuffle on every Room invalidation.
     */
    @Query(
        """
        SELECT * FROM tracks
        WHERE playable = 1
        ORDER BY
            CASE WHEN id IN (SELECT trackId FROM favorites) THEN 0 ELSE 1 END,
            RANDOM()
        LIMIT :limit
        """
    )
    suspend fun quickPickCandidates(limit: Int): List<TrackEntity>

    /**
     * Forgotten favorites: saved tracks whose last play (or save date when
     * never played) is older than [cutoff], oldest first. History and favorites
     * changes invalidate the Flow automatically.
     */
    @Query(
        """
        SELECT t.* FROM tracks t
        JOIN favorites f ON f.trackId = t.id
        WHERE t.playable = 1
          AND COALESCE(
                (SELECT MAX(h.playedAt) FROM history h WHERE h.trackId = t.id),
                f.addedAt
              ) < :cutoff
        ORDER BY COALESCE(
                (SELECT MAX(h.playedAt) FROM history h WHERE h.trackId = t.id),
                f.addedAt
              ) ASC
        LIMIT :limit
        """
    )
    fun observeForgottenFavorites(cutoff: Long, limit: Int): Flow<List<TrackEntity>>

    /**
     * Offline "radio": more local tracks by the same artist, then the same
     * genre, never the seed track itself.
     */
    @Query(
        """
        SELECT * FROM tracks
        WHERE playable = 1 AND id != :excludeId
          AND (artist = :artist OR (genre IS NOT NULL AND genre = :genre))
        ORDER BY RANDOM()
        LIMIT :limit
        """
    )
    suspend fun radioCandidates(
        excludeId: String,
        artist: String,
        genre: String?,
        limit: Int
    ): List<TrackEntity>

    @Query("SELECT COUNT(*) FROM tracks WHERE playable = 1")
    fun observeLocalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM tracks WHERE playable = 1")
    suspend fun localCount(): Int

    @Query("SELECT * FROM tracks WHERE playable = 1 AND album = :album ORDER BY trackNumber")
    fun observeAlbumTracks(album: String): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE playable = 1 AND artist = :artist ORDER BY title COLLATE NOCASE")
    fun observeArtistTracks(artist: String): Flow<List<TrackEntity>>

    @Query(
        """
        SELECT album, MIN(artist) AS artist, MIN(artworkUri) AS artworkUri, COUNT(*) AS trackCount
        FROM tracks WHERE playable = 1
        GROUP BY album ORDER BY album COLLATE NOCASE
        """
    )
    fun observeAlbums(): Flow<List<AlbumSummary>>

    @Query(
        """
        SELECT artist, COUNT(*) AS trackCount, MIN(artworkUri) AS artworkUri
        FROM tracks WHERE playable = 1 AND artist != ''
        GROUP BY artist ORDER BY artist COLLATE NOCASE
        """
    )
    fun observeArtists(): Flow<List<ArtistSummary>>

    @Query(
        """
        SELECT * FROM tracks WHERE playable = 1 AND source = 'LOCAL'
        AND (:genre = '' OR genre = :genre)
        ORDER BY title COLLATE NOCASE
        """
    )
    fun observeLocalByGenre(genre: String): Flow<List<TrackEntity>>

    @Query(
        """
        SELECT DISTINCT genre FROM tracks
        WHERE playable = 1 AND source = 'LOCAL' AND genre IS NOT NULL AND genre != ''
        ORDER BY genre COLLATE NOCASE
        """
    )
    fun observeGenres(): Flow<List<String>>

    @Upsert
    suspend fun upsertAll(tracks: List<TrackEntity>)

    @Query("SELECT * FROM tracks")
    suspend fun allOnce(): List<TrackEntity>

    @Query("DELETE FROM tracks WHERE source = 'LOCAL'")
    suspend fun clearLocalTracks()

    @Query("DELETE FROM tracks WHERE source = 'LOCAL' AND id NOT IN (:ids)")
    suspend fun deleteLocalNotIn(ids: List<String>)

    @Query("DELETE FROM tracks WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface FavoriteDao {

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN favorites f ON t.id = f.trackId
        ORDER BY f.addedAt DESC
        """
    )
    fun observeFavoriteTracks(): Flow<List<TrackEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE trackId = :trackId)")
    fun observeIsFavorite(trackId: String): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE trackId = :trackId)")
    suspend fun isFavorite(trackId: String): Boolean

    @Query("SELECT COUNT(*) FROM favorites")
    fun observeFavoriteCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun add(favorite: FavoriteEntity)

    @Query("SELECT * FROM favorites")
    suspend fun all(): List<FavoriteEntity>

    @Query("DELETE FROM favorites WHERE trackId = :trackId")
    suspend fun remove(trackId: String)
}

@Dao
interface HistoryDao {

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN (
            SELECT trackId, MAX(playedAt) AS lastPlayed
            FROM history GROUP BY trackId
        ) h ON t.id = h.trackId
        ORDER BY h.lastPlayed DESC
        LIMIT :limit
        """
    )
    fun observeRecentlyPlayed(limit: Int): Flow<List<TrackEntity>>

    @Query(
        """
        SELECT t.id AS trackId, t.title AS title, t.artist AS artist, COUNT(h.id) AS plays
        FROM tracks t INNER JOIN history h ON t.id = h.trackId
        GROUP BY t.id ORDER BY plays DESC, t.title COLLATE NOCASE
        LIMIT :limit
        """
    )
    fun observeTopTracks(limit: Int): Flow<List<TopTrackRow>>

    @Query(
        """
        SELECT t.artist AS artist, COUNT(h.id) AS plays
        FROM tracks t INNER JOIN history h ON t.id = h.trackId
        WHERE t.artist != ''
        GROUP BY t.artist ORDER BY plays DESC
        LIMIT :limit
        """
    )
    fun observeTopArtists(limit: Int): Flow<List<TopArtistRow>>

    @Query(
        """
        SELECT t.id AS trackId, t.title AS title, t.artist AS artist,
               t.album AS album, t.genre AS genre, t.durationMs AS durationMs,
               h.playedAt AS playedAt
        FROM history h INNER JOIN tracks t ON t.id = h.trackId
        WHERE h.playedAt >= :from AND h.playedAt <= :to
        ORDER BY h.playedAt ASC
        """
    )
    fun observeReplayRows(from: Long, to: Long): Flow<List<ReplayPlayRow>>

    @Query(
        """
        SELECT t.*, h.playedAt AS playedAt
        FROM history h INNER JOIN tracks t ON t.id = h.trackId
        ORDER BY h.playedAt DESC
        LIMIT :limit
        """
    )
    fun observeHistory(limit: Int): Flow<List<HistoryTrackRow>>

    @Query("SELECT COUNT(*) FROM history")
    fun observePlayCount(): Flow<Int>

    @Query(
        """
        SELECT COALESCE(SUM(t.durationMs), 0)
        FROM tracks t INNER JOIN history h ON t.id = h.trackId
        """
    )
    fun observeListeningMs(): Flow<Long>

    @Insert
    suspend fun insert(history: HistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(history: List<HistoryEntity>)

    @Query("SELECT * FROM history")
    suspend fun all(): List<HistoryEntity>

    @Query("DELETE FROM history WHERE playedAt < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)

    @Query("DELETE FROM history")
    suspend fun clearHistory()
}

@Dao
interface PlaylistDao {

    @Query(
        """
        SELECT p.id, p.name, p.description, p.coverUri, p.isImported, p.source,
               COUNT(pt.trackId) AS trackCount
        FROM playlists p
        LEFT JOIN playlist_tracks pt ON p.id = pt.playlistId
        GROUP BY p.id
        ORDER BY p.updatedAt DESC
        """
    )
    fun observeSummaries(): Flow<List<PlaylistSummary>>

    @Query("SELECT * FROM playlists WHERE id = :id LIMIT 1")
    suspend fun getPlaylist(id: Long): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE remoteId = :remoteId LIMIT 1")
    suspend fun getByRemoteId(remoteId: String): PlaylistEntity?

    @Transaction
    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN playlist_tracks pt ON t.id = pt.trackId
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.position
        """
    )
    fun observeTracks(playlistId: Long): Flow<List<TrackEntity>>

    @Insert
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query(
        """
        UPDATE playlists SET name = :name, description = :description,
               coverUri = :coverUri, updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updatePlaylist(
        id: Long,
        name: String,
        description: String?,
        coverUri: String?,
        updatedAt: Long
    )

    @Query("UPDATE playlists SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touch(id: Long, updatedAt: Long)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("DELETE FROM playlists WHERE source = :source")
    suspend fun deleteBySource(source: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addTrack(entry: PlaylistTrackEntity)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrack(playlistId: Long, trackId: String)

    /** Drops membership rows only; the playlist row keeps its local id. */
    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearTracks(playlistId: Long)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun nextPosition(playlistId: Long): Int

    @Query("SELECT trackId FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY position")
    suspend fun trackIds(playlistId: Long): List<String>

    @Query(
        "UPDATE playlist_tracks SET position = :position " +
            "WHERE playlistId = :playlistId AND trackId = :trackId"
    )
    suspend fun updatePosition(playlistId: Long, trackId: String, position: Int)

    @Query("SELECT * FROM playlists")
    suspend fun allOnce(): List<PlaylistEntity>

    @Query("SELECT * FROM playlist_tracks")
    suspend fun allMemberships(): List<PlaylistTrackEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addTracks(entries: List<PlaylistTrackEntity>)
}
