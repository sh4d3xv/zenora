/*
 * ZENORA — GPL-3.0
 * Pure helpers for recognising YouTube / YouTube Music playlist links that
 * users paste into search.
 */
package com.zenora.music.data.remote.ytmusic

object YouTubePlaylistLinks {

    private val listParam = Regex("[?&]list=([A-Za-z0-9_-]+)")

    /** Returns the raw `list=` id, or null when the text is not a YouTube link. */
    fun playlistId(input: String): String? {
        if (!input.contains("youtu", ignoreCase = true)) return null
        return listParam.find(input)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    /** The browse id the innertube endpoint expects (`VL` prefix). */
    fun browseId(input: String): String? =
        playlistId(input)?.let { if (it.startsWith("VL")) it else "VL$it" }
}
