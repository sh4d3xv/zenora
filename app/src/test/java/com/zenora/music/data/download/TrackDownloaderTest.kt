package com.zenora.music.data.download

import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TrackDownloaderTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val source = DownloadSource(
        url = "https://example.invalid/audio",
        headers = mapOf("User-Agent" to "zenora-test"),
        mimeType = "audio/mp4",
        quality = "160 kbps"
    )

    private fun downloader(root: File, transport: DownloadTransport) =
        TrackDownloader(transport, DownloadFileStore(root))

    @Test
    fun `a complete download only exists under its final name`() = runTest {
        val root = temp.newFolder("media")
        val bytes = ByteArray(4_096) { (it % 251).toByte() }
        val store = DownloadFileStore(root)
        val transport = object : DownloadTransport {
            override suspend fun download(
                source: DownloadSource,
                sink: OutputStream,
                onProgress: suspend (Long, Long) -> Unit
            ): Long {
                sink.write(bytes, 0, 1_024)
                onProgress(1_024, bytes.size.toLong())
                sink.write(bytes, 1_024, bytes.size - 1_024)
                onProgress(bytes.size.toLong(), bytes.size.toLong())
                return bytes.size.toLong()
            }
        }

        val outcome = downloader(root, transport).download("youtube:abc", source) { _, _ -> }

        assertTrue(outcome is DownloadOutcome.Done)
        outcome as DownloadOutcome.Done
        assertEquals(4_096L, outcome.bytes)
        assertEquals(4_096L, outcome.totalBytes)
        assertEquals("160 kbps", outcome.quality)
        assertEquals(File(root, "youtube_abc.m4a").absolutePath, outcome.path)
        assertTrue(store.exists("youtube_abc.m4a"))
        assertFalse(store.partFile("youtube_abc.m4a").exists())
        assertEquals(bytes.toList(), store.finalFile("youtube_abc.m4a").readBytes().toList())
    }

    @Test
    fun `truncated transfers never reach the final name`() = runTest {
        val root = temp.newFolder("media")
        val store = DownloadFileStore(root)
        val transport = object : DownloadTransport {
            override suspend fun download(
                source: DownloadSource,
                sink: OutputStream,
                onProgress: suspend (Long, Long) -> Unit
            ): Long {
                sink.write(ByteArray(512))
                onProgress(512, 4_096)
                return 512
            }
        }

        val outcome = downloader(root, transport).download("youtube:abc", source) { _, _ -> }

        assertEquals("The download was truncated", (outcome as DownloadOutcome.Failed).message)
        assertFalse(store.exists("youtube_abc.m4a"))
        assertFalse(store.partFile("youtube_abc.m4a").exists())
    }

    @Test
    fun `a transport error leaves no file behind`() = runTest {
        val root = temp.newFolder("media")
        val store = DownloadFileStore(root)
        val transport = object : DownloadTransport {
            override suspend fun download(
                source: DownloadSource,
                sink: OutputStream,
                onProgress: suspend (Long, Long) -> Unit
            ): Long {
                sink.write(ByteArray(128))
                throw IOException("HTTP 403")
            }
        }

        val outcome = downloader(root, transport).download("youtube:abc", source) { _, _ -> }

        assertEquals("HTTP 403", (outcome as DownloadOutcome.Failed).message)
        assertFalse(store.exists("youtube_abc.m4a"))
        assertFalse(store.partFile("youtube_abc.m4a").exists())
    }

    @Test
    fun `cancellation propagates and deletes the part`() = runTest {
        val root = temp.newFolder("media")
        val store = DownloadFileStore(root)
        val transport = object : DownloadTransport {
            override suspend fun download(
                source: DownloadSource,
                sink: OutputStream,
                onProgress: suspend (Long, Long) -> Unit
            ): Long {
                sink.write(ByteArray(128))
                throw CancellationException("cancelled")
            }
        }

        var cancelled = false
        try {
            downloader(root, transport).download("youtube:abc", source) { _, _ -> }
        } catch (expected: CancellationException) {
            cancelled = true
        }

        assertTrue(cancelled)
        assertFalse(store.exists("youtube_abc.m4a"))
        assertFalse(store.partFile("youtube_abc.m4a").exists())
    }

    @Test
    fun `an empty response is a failure, not a zero byte track`() = runTest {
        val root = temp.newFolder("media")
        val store = DownloadFileStore(root)
        val transport = object : DownloadTransport {
            override suspend fun download(
                source: DownloadSource,
                sink: OutputStream,
                onProgress: suspend (Long, Long) -> Unit
            ): Long = 0L
        }

        val outcome = downloader(root, transport).download("youtube:abc", source) { _, _ -> }

        assertEquals("The download was empty", (outcome as DownloadOutcome.Failed).message)
        assertNull(store.finalFile("youtube_abc.m4a").takeIf { it.exists() })
    }
}
