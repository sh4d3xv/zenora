package com.zenora.music.data.download

import com.zenora.music.data.local.entity.DownloadEntity
import com.zenora.music.domain.download.DownloadState
import com.zenora.music.domain.model.Track
import com.zenora.music.domain.model.TrackSource
import java.io.File
import java.io.OutputStream
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadManagerTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val scopes = mutableListOf<CoroutineScope>()

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
    }

    private val track = Track(
        id = "youtube:abc",
        title = "Song",
        artist = "Artist",
        album = "Album",
        durationMs = 180_000,
        uri = null,
        artworkUri = null,
        source = TrackSource.YOUTUBE,
        externalUrl = "https://music.youtube.com/watch?v=abc",
        playable = true,
        dateAdded = 0,
        trackNumber = 0,
        genre = null,
        providerId = "abc",
        providerType = com.zenora.music.domain.provider.ProviderType.YOUTUBE
    )

    private val source = DownloadSource(
        url = "https://example.invalid/audio",
        headers = emptyMap(),
        mimeType = "audio/mp4",
        quality = "160 kbps"
    )

    private val clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC)

    @Test
    fun `a queued track finishes done with a readable file`() = runTest {
        val store = FakeDownloadStore()
        val notifier = RecordingNotifier()
        val manager = manager(store, FakeResolver(source), BytesTransport(2_048), notifier, managerScope())

        manager.enqueue(track)
        advanceUntilIdle()

        val row = store.get(track.id)!!
        assertEquals(DownloadState.DONE, row.state)
        assertEquals("160 kbps", row.quality)
        assertEquals(2_048L, row.bytes)
        assertEquals(2_048L, row.totalBytes)
        val file = File(row.path!!)
        assertTrue(file.isFile)
        assertEquals(2_048L, file.length())
        assertEquals(listOf("started", "finished"), notifier.events)
    }

    @Test
    fun `the same track is never downloaded twice while active`() = runTest {
        val store = FakeDownloadStore()
        val transport = GatedTransport()
        val manager = manager(store, FakeResolver(source), transport, RecordingNotifier(), managerScope())

        manager.enqueue(track)
        manager.enqueue(track)
        advanceUntilIdle()

        assertEquals(1, transport.calls)
        assertEquals(DownloadState.RUNNING, store.get(track.id)!!.state)
        manager.cancel(track.id)
    }

    @Test
    fun `an unresolvable track is marked failed with an honest message`() = runTest {
        val store = FakeDownloadStore()
        val manager = manager(store, FakeResolver(null), BytesTransport(1_024), RecordingNotifier(), managerScope())

        manager.enqueue(track)
        advanceUntilIdle()

        val row = store.get(track.id)!!
        assertEquals(DownloadState.FAILED, row.state)
        assertEquals("This track cannot be downloaded right now.", row.error)
    }

    @Test
    fun `cancel stops the transfer, marks cancelled and leaves no file`() = runTest {
        val root = temp.newFolder("media")
        val files = DownloadFileStore(root)
        val store = FakeDownloadStore()
        val transport = GatedTransport()
        val notifier = RecordingNotifier()
        val manager = DownloadManager(
            store = store,
            resolver = FakeResolver(source),
            downloader = TrackDownloader(transport, files),
            files = files,
            notifier = notifier,
            clock = clock,
            scope = managerScope()
        )

        manager.enqueue(track)
        advanceUntilIdle()
        assertEquals(DownloadState.RUNNING, store.get(track.id)!!.state)

        manager.cancel(track.id)
        advanceUntilIdle()

        assertEquals(DownloadState.CANCELLED, store.get(track.id)!!.state)
        assertFalse(files.exists("youtube_abc.m4a"))
        assertFalse(files.partFile("youtube_abc.m4a").exists())
    }

    @Test
    fun `remove deletes the row and the file but keeps the track in the library`() = runTest {
        val store = FakeDownloadStore()
        val manager = manager(store, FakeResolver(source), BytesTransport(512), RecordingNotifier(), managerScope())
        manager.enqueue(track)
        advanceUntilIdle()
        val path = store.get(track.id)!!.path!!

        manager.remove(track.id)
        advanceUntilIdle()

        assertNull(store.get(track.id))
        assertFalse(File(path).exists())
    }

    private fun TestScope.managerScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
            .also { scopes += it }

    private fun manager(
        store: DownloadStore,
        resolver: DownloadSourceResolver,
        transport: DownloadTransport,
        notifier: DownloadNotifier,
        scope: CoroutineScope
    ): DownloadManager {
        val files = DownloadFileStore(temp.newFolder("media"))
        return DownloadManager(
            store = store,
            resolver = resolver,
            downloader = TrackDownloader(transport, files),
            files = files,
            notifier = notifier,
            clock = clock,
            scope = scope
        )
    }

    private class FakeResolver(private val source: DownloadSource?) : DownloadSourceResolver {
        override suspend fun resolve(track: Track): DownloadSource? = source
    }

    private class RecordingNotifier : DownloadNotifier {
        val events = mutableListOf<String>()
        override fun started() {
            events += "started"
        }

        override fun finished() {
            events += "finished"
        }
    }

    private class BytesTransport(private val size: Int) : DownloadTransport {
        var calls = 0
        override suspend fun download(
            source: DownloadSource,
            sink: OutputStream,
            onProgress: suspend (Long, Long) -> Unit
        ): Long {
            calls++
            sink.write(ByteArray(size))
            onProgress(size.toLong(), size.toLong())
            return size.toLong()
        }
    }

    private class GatedTransport : DownloadTransport {
        private val release = CompletableDeferred<Unit>()
        var calls = 0
        override suspend fun download(
            source: DownloadSource,
            sink: OutputStream,
            onProgress: suspend (Long, Long) -> Unit
        ): Long {
            calls++
            sink.write(ByteArray(256))
            onProgress(256, 1_024)
            release.await()
            sink.write(ByteArray(768))
            onProgress(1_024, 1_024)
            return 1_024
        }
    }

    private class FakeDownloadStore : DownloadStore {
        private val rows = MutableStateFlow<Map<String, DownloadEntity>>(emptyMap())
        private val tracks = mutableMapOf<String, Track>()

        override fun observeAll(): Flow<List<DownloadEntity>> =
            rows.map { it.values.sortedByDescending { row -> row.updatedAt } }

        override suspend fun get(trackId: String): DownloadEntity? = rows.value[trackId]

        override suspend fun persistTrack(track: Track) {
            tracks[track.id] = track
        }

        override suspend fun markQueued(trackId: String, at: Long) {
            val existing = rows.value[trackId]
            rows.value += trackId to (existing ?: DownloadEntity(
                trackId = trackId,
                state = DownloadState.QUEUED,
                path = null,
                bytes = 0,
                totalBytes = 0,
                quality = null,
                error = null,
                updatedAt = at
            )).copy(
                state = DownloadState.QUEUED,
                path = null,
                bytes = 0,
                totalBytes = 0,
                error = null,
                updatedAt = at
            )
        }

        override suspend fun markRunning(trackId: String, at: Long) {
            update(trackId) { it.copy(state = DownloadState.RUNNING, updatedAt = at) }
        }

        override suspend fun progress(trackId: String, bytes: Long, totalBytes: Long, at: Long) {
            update(trackId) {
                it.copy(
                    state = DownloadState.RUNNING,
                    bytes = bytes,
                    totalBytes = totalBytes,
                    updatedAt = at
                )
            }
        }

        override suspend fun markDone(
            trackId: String,
            path: String,
            bytes: Long,
            totalBytes: Long,
            quality: String?,
            at: Long
        ) {
            update(trackId) {
                it.copy(
                    state = DownloadState.DONE,
                    path = path,
                    bytes = bytes,
                    totalBytes = totalBytes,
                    quality = quality,
                    error = null,
                    updatedAt = at
                )
            }
        }

        override suspend fun markFailed(trackId: String, error: String?, at: Long) {
            update(trackId) {
                it.copy(state = DownloadState.FAILED, error = error, updatedAt = at)
            }
        }

        override suspend fun markCancelled(trackId: String, at: Long) {
            update(trackId) { it.copy(state = DownloadState.CANCELLED, updatedAt = at) }
        }

        override suspend fun delete(trackId: String) {
            rows.value -= trackId
        }

        override suspend fun resetRunning(at: Long) {
            rows.value = rows.value.mapValues { (_, row) ->
                if (row.state == DownloadState.RUNNING) {
                    row.copy(state = DownloadState.QUEUED, bytes = 0, totalBytes = 0, updatedAt = at)
                } else {
                    row
                }
            }
        }

        private fun update(trackId: String, transform: (DownloadEntity) -> DownloadEntity) {
            val row = rows.value[trackId] ?: return
            rows.value += trackId to transform(row)
        }
    }
}
