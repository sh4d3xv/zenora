/*
 * ZENORA — GPL-3.0
 * Adapted from BitChord's `ChunkedDataSource` (GPL-3.0). See NOTICE.md.
 *
 * googlevideo answers a bounded byte range at line rate but paces a
 * continuous, open-ended read down to roughly playback speed. Measured on this
 * build host, on the same track and over the same connection, seconds apart:
 *
 *   open-ended read      3.3 MB in 90.9 s   (~36 kB/s, stalls within a minute)
 *   eight 1 MB ranges    3.3 MB in  1.8 s   (~1.8 MB/s)
 *
 * Media3 opens a progressive source at position 0 with an unknown length, so
 * without this wrapper the player is always on the slow path. Here every read
 * is served as a run of bounded ranges while everything above sees one
 * continuous stream of the length it asked for.
 */
package com.zenora.music.playback

import android.net.Uri
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener

@UnstableApi
class ChunkedDataSource(
    private val upstream: DataSource,
    private val chunkBytes: Long
) : DataSource {

    private var baseSpec: DataSpec? = null
    private var position = 0L
    private var bytesRemaining = 0L
    private var chunkRemaining = 0L
    private var chunkOpen = false

    /** Set when the request cannot be improved on and is simply forwarded. */
    private var passthrough = false

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    /**
     * The total size has to be known up front, otherwise there is no way to say
     * where the last range ends. Every progressive googlevideo URL carries it
     * as `clen`; anything else is forwarded untouched.
     */
    override fun open(dataSpec: DataSpec): Long {
        baseSpec = dataSpec
        position = dataSpec.position

        val total = dataSpec.uri.getQueryParameter("clen")?.toLongOrNull()
        if (total == null || total <= 0L) {
            passthrough = true
            chunkOpen = true
            return upstream.open(dataSpec)
        }

        passthrough = false
        val end = if (dataSpec.length == C.LENGTH_UNSET.toLong()) {
            total
        } else {
            minOf(total, position + dataSpec.length)
        }
        bytesRemaining = (end - position).coerceAtLeast(0L)
        if (bytesRemaining > 0) openChunk()
        return bytesRemaining
    }

    private fun openChunk() {
        val length = minOf(chunkBytes, bytesRemaining)
        val spec = requireNotNull(baseSpec).buildUpon()
            .setPosition(position)
            .setLength(length)
            .build()
        try {
            upstream.open(spec)
        } catch (error: Exception) {
            val who = spec.uri.host ?: spec.uri.toString().take(120)
            Log.w(TAG, "$who refused range $position-${position + length - 1}: ${error.message}")
            throw error
        }
        chunkRemaining = length
        chunkOpen = true
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (passthrough) return upstream.read(buffer, offset, length)
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        // A range that ends early is re-opened for the bytes that did not
        // arrive; the attempt limit stops a server that has decided to send
        // nothing from spinning here forever.
        repeat(MAX_EMPTY_RANGES) {
            if (chunkRemaining == 0L) {
                closeChunk()
                openChunk()
            }
            val read = upstream.read(buffer, offset, minOf(length.toLong(), chunkRemaining).toInt())
            if (read != C.RESULT_END_OF_INPUT) {
                position += read
                chunkRemaining -= read
                bytesRemaining -= read
                return read
            }
            chunkRemaining = 0L
        }
        return C.RESULT_END_OF_INPUT
    }

    private fun closeChunk() {
        if (chunkOpen) {
            upstream.close()
            chunkOpen = false
        }
    }

    override fun getUri(): Uri? = upstream.uri ?: baseSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        closeChunk()
        baseSpec = null
        bytesRemaining = 0L
        chunkRemaining = 0L
    }

    /** Wraps [upstream] so everything opened through it is served as ranges. */
    class Factory(
        private val upstream: DataSource.Factory,
        private val chunkBytes: Long = DEFAULT_CHUNK_BYTES
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            ChunkedDataSource(upstream.createDataSource(), chunkBytes)
    }

    private companion object {
        const val TAG = "ZenoraChunk"

        /** Enough to ride out a truncated range, not enough to hang on a dead one. */
        const val MAX_EMPTY_RANGES = 3

        /** Largest single range googlevideo serves at line rate for the clients we use. */
        const val DEFAULT_CHUNK_BYTES = 1L * 1024 * 1024
    }
}
