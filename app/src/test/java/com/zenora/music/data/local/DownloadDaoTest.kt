package com.zenora.music.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.zenora.music.data.local.dao.DownloadDao
import com.zenora.music.data.local.entity.DownloadEntity
import com.zenora.music.data.local.entity.TrackEntity
import com.zenora.music.domain.download.DownloadState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DownloadDaoTest {

    private lateinit var db: ZenoraDatabase
    private lateinit var dao: DownloadDao

    private val track = TrackEntity(
        id = "youtube:abc",
        title = "Song",
        artist = "Artist",
        album = "Album",
        durationMs = 1_800_000,
        uri = null,
        artworkUri = null,
        source = "YOUTUBE",
        externalUrl = "https://music.youtube.com/watch?v=abc",
        playable = true,
        dateAdded = 100,
        trackNumber = 0,
        genre = null
    )

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ZenoraDatabase::class.java
        )
            .allowMainThreadQueries()
            .build()
        dao = db.downloadDao()
        runBlocking { db.trackDao().upsertAll(listOf(track)) }
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun queued() = DownloadEntity(
        trackId = track.id,
        state = DownloadState.QUEUED,
        path = null,
        bytes = 0,
        totalBytes = 0,
        quality = null,
        error = null,
        updatedAt = 1_000
    )

    @Test
    fun `upsert stores and reads the enum by name`() = runBlocking {
        val entity = queued()
        dao.upsert(entity)

        assertEquals(entity, dao.get(track.id))
        assertEquals(entity, dao.observeAll().first().single())
    }

    @Test
    fun `progress then done records a complete file`() = runBlocking {
        dao.upsert(queued())
        dao.updateProgress(
            trackId = track.id,
            state = DownloadState.RUNNING,
            bytes = 512,
            totalBytes = 4_096,
            updatedAt = 2_000
        )

        val running = dao.get(track.id)!!
        assertEquals(DownloadState.RUNNING, running.state)
        assertEquals(512L, running.bytes)
        assertEquals(4_096L, running.totalBytes)
        assertEquals(listOf(track.id), dao.observeActive().first().map { it.trackId })

        dao.markDone(
            trackId = track.id,
            path = "/data/files/media/youtube-abc.m4a",
            bytes = 4_096,
            totalBytes = 4_096,
            quality = "HIGH",
            updatedAt = 3_000
        )

        val done = dao.get(track.id)!!
        assertEquals(DownloadState.DONE, done.state)
        assertEquals("/data/files/media/youtube-abc.m4a", done.path)
        assertEquals("HIGH", done.quality)
        assertNull(done.error)
        assertEquals(listOf(track.id), dao.trackIds(DownloadState.DONE))
        assertEquals(4_096L, dao.totalBytes(DownloadState.DONE))
        assertEquals(1, dao.count())
    }

    @Test
    fun `failure keeps the error and requeue clears stale progress`() = runBlocking {
        dao.upsert(queued())
        dao.updateProgress(track.id, DownloadState.RUNNING, 100, 1_000, 2_000)
        dao.markFailed(track.id, "HTTP 403", 3_000)

        val failed = dao.get(track.id)!!
        assertEquals(DownloadState.FAILED, failed.state)
        assertEquals("HTTP 403", failed.error)
        assertEquals(100L, failed.bytes)

        dao.requeue(track.id, 4_000)
        val retried = dao.get(track.id)!!
        assertEquals(DownloadState.QUEUED, retried.state)
        assertNull(retried.path)
        assertNull(retried.error)
        assertEquals(0L, retried.bytes)
        assertEquals(0L, retried.totalBytes)
        assertEquals(4_000L, retried.updatedAt)
    }

    @Test
    fun `delete removes one row and delete all empties the table`() = runBlocking {
        val second = track.copy(id = "youtube:def", title = "Other")
        db.trackDao().upsertAll(listOf(second))
        dao.upsert(queued())
        dao.upsert(queued().copy(trackId = second.id))

        dao.delete(track.id)
        assertNull(dao.get(track.id))
        assertEquals(1, dao.count())

        dao.deleteAll()
        assertEquals(0, dao.count())
    }

    @Test
    fun `reset running returns interrupted rows to the queue without stale bytes`() = runBlocking {
        dao.upsert(queued())
        dao.updateProgress(track.id, DownloadState.RUNNING, 900, 1_000, 2_000)

        dao.resetRunning(5_000)

        val row = dao.get(track.id)!!
        assertEquals(DownloadState.QUEUED, row.state)
        assertEquals(0L, row.bytes)
        assertEquals(0L, row.totalBytes)
        assertNull(row.error)
        assertEquals(5_000L, row.updatedAt)
    }

    @Test
    fun `deleting the track cascades to its download row`() = runBlocking {
        dao.upsert(queued())

        db.trackDao().deleteById(track.id)

        assertEquals(0, dao.count())
        assertNull(dao.get(track.id))
    }
}
