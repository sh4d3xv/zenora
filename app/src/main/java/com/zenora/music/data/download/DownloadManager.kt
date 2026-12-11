/*
 * ZENORA — GPL-3.0
 * Owns the download queue. One download runs at a time (B2); the queue is
 * additive for albums and playlists in B4. State lives in Room, so the UI and
 * the foreground service read the same truth and a process death leaves rows
 * that the next start resets honestly to QUEUED.
 */
package com.zenora.music.data.download

import com.zenora.music.data.local.entity.DownloadEntity
import com.zenora.music.domain.download.DownloadState
import com.zenora.music.domain.model.Track
import com.zenora.music.di.ApplicationScope
import java.io.File
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Singleton
class DownloadManager @Inject constructor(
    private val store: DownloadStore,
    private val resolver: DownloadSourceResolver,
    private val downloader: TrackDownloader,
    private val files: DownloadFileStore,
    private val notifier: DownloadNotifier,
    private val clock: Clock,
    @ApplicationScope private val scope: CoroutineScope
) {

    val downloads: StateFlow<List<DownloadEntity>> = store.observeAll()
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val queue = Mutex()
    private val lock = Any()
    private val jobs = mutableMapOf<String, Job>()
    private val ready = CompletableDeferred<Unit>()

    init {
        scope.launch {
            // A `.part` from a dead process is not resumable, and a RUNNING row
            // would otherwise show a progress bar that never moves.
            files.deletePartials()
            store.resetRunning(clock.millis())
            ready.complete(Unit)
        }
    }

    /** Queues one track. Safe to call twice; an active or cached track is kept. */
    fun enqueue(track: Track) {
        scope.launch {
            val existing = store.get(track.id)
            if (existing != null && existing.state == DownloadState.DONE && isUsable(existing.path)) {
                return@launch
            }
            if (isActive(track.id)) return@launch

            store.persistTrack(track)
            store.markQueued(track.id, clock.millis())
            notifier.started()
            start(track)
        }
    }

    fun cancel(trackId: String) {
        jobFor(trackId)?.cancel()
        scope.launch {
            val row = store.get(trackId) ?: return@launch
            if (!row.state.isActive) return@launch
            files.deleteForTrack(trackId)
            store.markCancelled(trackId, clock.millis())
        }
    }

    /** Deletes the local file and its row; the track stays in the library. */
    fun remove(trackId: String) {
        jobFor(trackId)?.cancel()
        scope.launch {
            files.deleteForTrack(trackId)
            store.delete(trackId)
        }
    }

    fun retry(track: Track) = enqueue(track)

    private suspend fun start(track: Track) {
        val job = scope.launch {
            ready.await()
            queue.withLock { process(track) }
        }
        synchronized(lock) {
            if (jobs[track.id]?.isActive == true) {
                job.cancel()
                return
            }
            jobs[track.id] = job
        }
        job.invokeOnCompletion {
            synchronized(lock) { jobs.remove(track.id) }
            if (activeJobCount() == 0) notifier.finished()
        }
    }

    private suspend fun process(track: Track) {
        val row = store.get(track.id) ?: return
        if (row.state != DownloadState.QUEUED) return
        store.markRunning(track.id, clock.millis())

        val source = try {
            resolver.resolve(track)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            null
        }
        if (source == null) {
            store.markFailed(
                trackId = track.id,
                error = "This track cannot be downloaded right now.",
                at = clock.millis()
            )
            return
        }

        val outcome = try {
            downloader.download(track.id, source) { bytes, total ->
                store.progress(track.id, bytes, total, clock.millis())
            }
        } catch (cancelled: CancellationException) {
            files.deleteForTrack(track.id)
            store.markCancelled(track.id, clock.millis())
            throw cancelled
        }

        when (outcome) {
            is DownloadOutcome.Done -> store.markDone(
                trackId = track.id,
                path = outcome.path,
                bytes = outcome.bytes,
                totalBytes = outcome.totalBytes,
                quality = outcome.quality,
                at = clock.millis()
            )
            is DownloadOutcome.Failed -> {
                files.deleteForTrack(track.id)
                store.markFailed(track.id, outcome.message, clock.millis())
            }
        }
    }

    private fun isActive(trackId: String): Boolean = jobFor(trackId)?.isActive == true

    private fun jobFor(trackId: String): Job? = synchronized(lock) { jobs[trackId] }

    private fun activeJobCount(): Int = synchronized(lock) { jobs.values.count { it.isActive } }

    private fun isUsable(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val file = File(path)
        return file.isFile && file.length() > 0
    }
}
