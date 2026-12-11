/*
 * ZENORA — GPL-3.0
 * File naming for the offline cache. Pure Kotlin so the rules are unit tested
 * without Android.
 *
 * One track owns at most one file. The track id is sanitised into a stable base
 * name and the container comes from the resolved MIME type, so an id can never
 * escape the download directory. A download is written to `<name>.part` and
 * only renamed to `<name>` after the last byte has been flushed.
 */
package com.zenora.music.data.download

object DownloadNaming {

    private const val MAX_BASE_LENGTH = 96
    private val unsafe = Regex("[^A-Za-z0-9._-]")

    fun baseName(trackId: String): String {
        val cleaned = unsafe.replace(trackId, "_")
            .trimStart('.', '_')
        val capped = if (cleaned.length > MAX_BASE_LENGTH) {
            cleaned.take(MAX_BASE_LENGTH)
        } else {
            cleaned
        }
        // A blank or all-punctuation id still needs a real file name.
        return capped.ifBlank { "track" }
    }

    /**
     * Container extension for the resolved stream. The MIME type may carry
     * parameters (`audio/webm; codecs=opus`), so only the media type is read.
     */
    fun extensionFor(mimeType: String?): String {
        val mediaType = mimeType
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase()
        return when (mediaType) {
            "audio/mp4", "audio/m4a", "audio/x-m4a", "audio/aac" -> "m4a"
            "audio/webm", "video/webm" -> "webm"
            "audio/ogg", "application/ogg", "audio/opus" -> "ogg"
            "audio/mpeg", "audio/mp3" -> "mp3"
            "audio/flac", "audio/x-flac" -> "flac"
            "audio/wav", "audio/x-wav", "audio/wave" -> "wav"
            else -> "bin"
        }
    }

    fun fileName(trackId: String, mimeType: String?): String =
        "${baseName(trackId)}.${extensionFor(mimeType)}"

    fun partName(fileName: String): String = "$fileName.part"
}
