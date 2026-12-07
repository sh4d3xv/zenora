package com.zenora.music.data.repository

import com.zenora.music.data.local.dao.PlaylistDao
import com.zenora.music.data.local.entity.PlaylistEntity
import com.zenora.music.data.local.entity.PlaylistTrackEntity
import com.zenora.music.data.local.toDomain
import com.zenora.music.domain.model.Playlist
import com.zenora.music.domain.model.Track
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class PlaylistRepository @Inject constructor(
    private val playlistDao: PlaylistDao
) {
    val playlists: Flow<List<Playlist>> =
        playlistDao.observeSummaries().map { rows -> rows.map { it.toDomain() } }

    fun tracks(playlistId: Long): Flow<List<Track>> =
        playlistDao.observeTracks(playlistId).map { rows -> rows.map { it.toDomain() } }

    suspend fun create(name: String, description: String? = null): Long {
        val now = System.currentTimeMillis()
        return playlistDao.insertPlaylist(
            PlaylistEntity(
                name = name.trim().ifBlank { "Untitled playlist" },
                description = description?.trim()?.ifBlank { null },
                coverUri = null,
                createdAt = now,
                updatedAt = now,
                source = "LOCAL",
                remoteId = null,
                isImported = false
            )
        )
    }

    suspend fun rename(id: Long, name: String, description: String?) {
        val existing = playlistDao.getPlaylist(id) ?: return
        playlistDao.updatePlaylist(
            id = id,
            name = name.trim().ifBlank { existing.name },
            description = description,
            coverUri = existing.coverUri,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun delete(id: Long) = playlistDao.deletePlaylist(id)

    suspend fun addTrack(playlistId: Long, trackId: String) {
        val position = playlistDao.nextPosition(playlistId)
        playlistDao.addTrack(
            PlaylistTrackEntity(
                playlistId = playlistId,
                trackId = trackId,
                position = position,
                addedAt = System.currentTimeMillis()
            )
        )
        playlistDao.touch(playlistId, System.currentTimeMillis())
    }

    suspend fun removeTrack(playlistId: Long, trackId: String) {
        playlistDao.removeTrack(playlistId, trackId)
        playlistDao.touch(playlistId, System.currentTimeMillis())
    }

    /** Moves one row inside a playlist and rewrites the dense position order. */
    suspend fun moveTrack(playlistId: Long, from: Int, to: Int) {
        val ids = playlistDao.trackIds(playlistId).toMutableList()
        if (from !in ids.indices || to !in ids.indices || from == to) return
        ids.add(to, ids.removeAt(from))
        ids.forEachIndexed { index, trackId ->
            playlistDao.updatePosition(playlistId, trackId, index)
        }
        playlistDao.touch(playlistId, System.currentTimeMillis())
    }

    suspend fun get(id: Long): PlaylistEntity? = playlistDao.getPlaylist(id)
}
