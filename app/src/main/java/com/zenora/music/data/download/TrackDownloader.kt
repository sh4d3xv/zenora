/*
 * ZENORA — GPL-3.0
 * Writes one track into the offline cache. The visible rule: a file only
 * appears under its final name after every byte arrived; failures leave no
 * partial file behind and cancellation never records DONE.
 */
package com.zenora.music.data.download

import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException

sealed interface DownloadOutcome {
    data class Done(
        val path: String,
        val bytes: Long,
        val totalBytes: Long,
        val quality: String?
    ) : DownloadOutcome

    data class Failed(val message: String) : DownloadOutcome
}

@Singleton
class TrackDownloader @Inject constructor(
    private val transport: DownloadTransport,
    private val files: DownloadFileStore
) {

    suspend fun download(
        trackId: String,
        source: DownloadSource,
        onProgress: suspend (bytes: Long, totalBytes: Long) -> Unit
    ): DownloadOutcome {
        val fileName = DownloadNaming.fileName(trackId, source.mimeType)
        files.ensureRoot()
        // A previous attempt (possibly from a dead process) is not resumable.
        files.deleteFile(fileName)

        var written = 0L
        var total = 0L
        try {
            files.openPart(fileName).use { sink ->
                written = transport.download(source, sink) { bytes, expected ->
                    total = expected
                    onProgress(bytes, expected)
                }
                sink.flush()
            }
        } catch (cancelled: CancellationException) {
            files.deleteFile(fileName)
            throw cancelled
        } catch (error: Exception) {
            files.deleteFile(fileName)
            return DownloadOutcome.Failed(error.message ?: "Download failed")
        }

        if (written <= 0L) {
            files.deleteFile(fileName)
            return DownloadOutcome.Failed("The download was empty")
        }
        if (total > 0L && written < total) {
            files.deleteFile(fileName)
            return DownloadOutcome.Failed("The download was truncated")
        }
        if (!files.promote(fileName)) {
            files.deleteFile(fileName)
            return DownloadOutcome.Failed("The file could not be finalized")
        }
        return DownloadOutcome.Done(
            path = files.finalFile(fileName).absolutePath,
            bytes = written,
            totalBytes = if (total > 0L) total else written,
            quality = source.quality
        )
    }
}
