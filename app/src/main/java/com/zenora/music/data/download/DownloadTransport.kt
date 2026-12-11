/*
 * ZENORA — GPL-3.0
 * Byte transport for offline downloads. Split behind an interface so the
 * downloader's atomic-file behaviour can be unit tested without a network.
 */
package com.zenora.music.data.download

import java.io.IOException
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Streams [source] into [sink] and returns the number of bytes written. */
interface DownloadTransport {
    suspend fun download(
        source: DownloadSource,
        sink: OutputStream,
        onProgress: suspend (bytes: Long, totalBytes: Long) -> Unit
    ): Long
}

@Singleton
class OkHttpDownloadTransport @Inject constructor(
    private val client: OkHttpClient
) : DownloadTransport {

    override suspend fun download(
        source: DownloadSource,
        sink: OutputStream,
        onProgress: suspend (bytes: Long, totalBytes: Long) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(source.url)
            .apply { source.headers.forEach { (name, value) -> header(name, value) } }
            .build()
        val call = client.newCall(request)
        val job = currentCoroutineContext().job
        // OkHttp's blocking read ignores coroutine cancellation, so tie the
        // call to the job. Without this a cancel leaves the socket reading.
        val cancelHandle = job.invokeOnCompletion { cause ->
            if (cause is CancellationException) call.cancel()
        }
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("Empty response")
                val total = body.contentLength()
                body.byteStream().use { input ->
                    val buffer = ByteArray(BUFFER_BYTES)
                    var written = 0L
                    var lastReport = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        sink.write(buffer, 0, read)
                        written += read
                        if (written - lastReport >= PROGRESS_STEP_BYTES ||
                            (total > 0 && written >= total)
                        ) {
                            onProgress(written, total)
                            lastReport = written
                        }
                    }
                    if (written == 0L) throw IOException("The server returned no audio")
                    onProgress(written, if (total > 0) total else written)
                    written
                }
            }
        } finally {
            cancelHandle.dispose()
        }
    }

    private companion object {
        const val BUFFER_BYTES = 64 * 1024
        const val PROGRESS_STEP_BYTES = 256 * 1024L
    }
}
