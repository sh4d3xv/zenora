package com.zenora.music.data.provider

import com.zenora.music.data.lyrics.LrcLibClient
import com.zenora.music.data.lyrics.LrcParser
import com.zenora.music.data.lyrics.LyricsDocument
import javax.inject.Inject
import javax.inject.Singleton

/**
 * LRCLIB — open, key-less community database that serves synchronized LRC.
 * This is the primary synced source for local files.
 */
@Singleton
class LrclibLyricsProvider @Inject constructor(
    private val client: LrcLibClient
) : LyricsProvider {

    override val id = "lrclib"
    override val label = "LRCLIB"
    override val official = false

    override suspend fun fetch(query: LyricsQuery): LyricsDocument? {
        val track = query.track
        val candidates = client.search(track.title, track.artist)
        val best = LyricsMatcher.bestLrcLib(candidates, track) ?: return null
        val synced = best.syncedLyrics
        if (!synced.isNullOrBlank()) {
            return LrcParser.parse(
                trackKey = track.id,
                raw = synced,
                provider = id,
                sourceLabel = label
            )
        }
        val plain = best.plainLyrics?.takeIf { it.isNotBlank() } ?: return null
        return LyricsDocument(
            trackKey = track.id,
            provider = id,
            lines = emptyList(),
            plainLyrics = plain,
            instrumental = best.instrumental,
            sourceLabel = label
        )
    }
}
