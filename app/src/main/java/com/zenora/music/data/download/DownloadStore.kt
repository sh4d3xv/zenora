/*
 * ZENORA — GPL-3.0
 * Persistence port used by the download queue. The Room implementation lives
 * below it; tests use an in-memory fake so the queue logic runs on the JVM.
 */
package com.zenora.music.data.download

import com.zenora.music.data.local.dao.DownloadDao
import com.zenora.music.data.local.dao.TrackDao
import com.zenora.music.data.local.entity.DownloadEntity
import com.zenora.music.data.local.toEntity
import com.zenora.music.domain.download.DownloadState
import com.zenora.music.domain.model.Track
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

interface DownloadStore {
    fun observeAll(): Flow<List<DownloadEntity>>
    suspend fun get(trackId: String): DownloadEntity?
    suspend fun persistTrack(track: Track)
    suspend fun markQueued(trackId: String, at: Long)
    suspend fun markRunning(trackId: String, at: Long)
    suspend fun progress(trackId: String, bytes: Long, totalBytes: Long, at: Long)
    suspend fun markDone(
        trackId: String,
        path: String,
        bytes: Long,
        totalBytes: Long,
        quality: String?,
        at: Long
    )
    suspend fun markFailed(trackId: String, error: String?, at: Long)
    suspend fun markCancelled(trackId: String, at: Long)
    suspend fun delete(trackId: String)
    suspend fun resetRunning(at: Long)
}

@Singleton
class RoomDownloadStore @Inject constructor(
    private val dao: DownloadDao,
    private val trackDao: TrackDao
) : DownloadStore {

    override fun observeAll(): Flow<List<DownloadEntity>> = dao.observeAll()

    override suspend fun get(trackId: String): DownloadEntity? = dao.get(trackId)

    override suspend fun persistTrack(track: Track) {
        trackDao.upsertAll(listOf(track.toEntity()))
    }

    override suspend fun markQueued(trackId: String, at: Long) {
        if (dao.get(trackId) == null) {
            dao.upsert(
                DownloadEntity(
                    trackId = trackId,
                    state = DownloadState.QUEUED,
                    path = null,
                    bytes = 0,
                    totalBytes = 0,
                    quality = null,
                    error = null,
                    updatedAt = at
                )
            )
        } else {
            dao.requeue(trackId, at)
        }
    }

    override suspend fun markRunning(trackId: String, at: Long) {
        dao.setState(trackId, DownloadState.RUNNING, at)
    }

    override suspend fun progress(trackId: String, bytes: Long, totalBytes: Long, at: Long) {
        dao.updateProgress(trackId, DownloadState.RUNNING, bytes, totalBytes, at)
    }

    override suspend fun markDone(
        trackId: String,
        path: String,
        bytes: Long,
        totalBytes: Long,
        quality: String?,
        at: Long
    ) {
        dao.markDone(trackId, path, bytes, totalBytes, quality, at)
    }

    override suspend fun markFailed(trackId: String, error: String?, at: Long) {
        dao.markFailed(trackId, error, at)
    }

    override suspend fun markCancelled(trackId: String, at: Long) {
        dao.setState(trackId, DownloadState.CANCELLED, at)
    }

    override suspend fun delete(trackId: String) {
        dao.delete(trackId)
    }

    override suspend fun resetRunning(at: Long) {
        dao.resetRunning(at)
    }
}
