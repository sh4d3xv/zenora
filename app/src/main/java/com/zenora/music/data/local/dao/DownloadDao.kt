package com.zenora.music.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.zenora.music.data.local.entity.DownloadEntity
import com.zenora.music.domain.download.DownloadState
import kotlinx.coroutines.flow.Flow

/**
 * Persistence for the offline cache. The service owns the state machine; this
 * DAO only records what happened so the queue survives process death.
 */
@Dao
interface DownloadDao {

    @Query("SELECT * FROM downloads ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE state IN (:states) ORDER BY updatedAt")
    fun observeByState(states: List<DownloadState>): Flow<List<DownloadEntity>>

    fun observeActive(): Flow<List<DownloadEntity>> =
        observeByState(listOf(DownloadState.QUEUED, DownloadState.RUNNING))

    @Query("SELECT * FROM downloads WHERE trackId = :trackId LIMIT 1")
    suspend fun get(trackId: String): DownloadEntity?

    @Query(
        """
        SELECT * FROM downloads
        WHERE trackId = :trackId AND state = :state
        LIMIT 1
        """
    )
    suspend fun get(trackId: String, state: DownloadState): DownloadEntity?

    @Upsert
    suspend fun upsert(entity: DownloadEntity)

    @Query("UPDATE downloads SET state = :state, updatedAt = :updatedAt WHERE trackId = :trackId")
    suspend fun setState(trackId: String, state: DownloadState, updatedAt: Long)

    @Query(
        """
        UPDATE downloads
        SET state = :state, bytes = :bytes, totalBytes = :totalBytes, updatedAt = :updatedAt
        WHERE trackId = :trackId
        """
    )
    suspend fun updateProgress(
        trackId: String,
        state: DownloadState,
        bytes: Long,
        totalBytes: Long,
        updatedAt: Long
    )

    @Query(
        """
        UPDATE downloads
        SET state = 'DONE', path = :path, bytes = :bytes, totalBytes = :totalBytes,
            quality = :quality, error = NULL, updatedAt = :updatedAt
        WHERE trackId = :trackId
        """
    )
    suspend fun markDone(
        trackId: String,
        path: String,
        bytes: Long,
        totalBytes: Long,
        quality: String?,
        updatedAt: Long
    )

    @Query(
        """
        UPDATE downloads
        SET state = 'FAILED', error = :error, updatedAt = :updatedAt
        WHERE trackId = :trackId
        """
    )
    suspend fun markFailed(trackId: String, error: String?, updatedAt: Long)

    /** Reset a terminal row back to the queue, discarding stale progress. */
    @Query(
        """
        UPDATE downloads
        SET state = 'QUEUED', path = NULL, bytes = 0, totalBytes = 0,
            error = NULL, updatedAt = :updatedAt
        WHERE trackId = :trackId
        """
    )
    suspend fun requeue(trackId: String, updatedAt: Long)

    /**
     * Called once on start-up: a RUNNING row belongs to a process that died,
     * and its partial file is discarded, so the track returns to the queue
     * instead of showing a progress bar that never moves.
     */
    @Query(
        """
        UPDATE downloads
        SET state = 'QUEUED', bytes = 0, totalBytes = 0, error = NULL,
            updatedAt = :updatedAt
        WHERE state = 'RUNNING'
        """
    )
    suspend fun resetRunning(updatedAt: Long)

    @Query("DELETE FROM downloads WHERE trackId = :trackId")
    suspend fun delete(trackId: String)

    @Query("DELETE FROM downloads")
    suspend fun deleteAll()

    @Query("SELECT trackId FROM downloads WHERE state = :state")
    suspend fun trackIds(state: DownloadState): List<String>

    @Query("SELECT COALESCE(SUM(bytes), 0) FROM downloads WHERE state = :state")
    suspend fun totalBytes(state: DownloadState): Long

    @Query("SELECT COUNT(*) FROM downloads")
    suspend fun count(): Int
}
