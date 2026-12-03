package com.zenora.music.data.provider

import com.zenora.music.data.lyrics.LyricsDocument
import com.zenora.music.data.lyrics.LyricsOvhClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Plain-text fallback. Provides unsynchronized words when no timed source
 * matched, so the lyrics sheet is still useful instead of empty.
 */
@Singleton
class LyricsOvhProvider @Inject constructor(
    private val client: LyricsOvhClient
) : LyricsProvider {

    override val id = "lyricsovh"
    override val label = "lyrics.ovh"
    override val official = false

    override suspend fun fetch(query: LyricsQuery): LyricsDocument? {
        val track = query.track
        val plain = client.fetch(track.artist, track.title) ?: return null
        return LyricsDocument(
            trackKey = track.id,
            provider = id,
            lines = emptyList(),
            plainLyrics = plain,
            instrumental = false,
            sourceLabel = label
        )
    }
}
