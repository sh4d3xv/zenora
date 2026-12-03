package com.zenora.music.data.provider

import com.zenora.music.data.lyrics.LyricLine
import com.zenora.music.data.lyrics.LyricsDocument
import com.zenora.music.data.remote.ytmusic.YtMusicClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * YouTube Music timed lyrics. Official catalogue data, unofficial endpoint:
 * the app never streams audio, it only reads the lyric sheet that the public
 * web player already renders.
 */
@Singleton
class YtMusicLyricsProvider @Inject constructor(
    private val client: YtMusicClient
) : LyricsProvider {

    override val id = "ytmusic"
    override val label = "YouTube Music"
    override val official = false

    override suspend fun fetch(query: LyricsQuery): LyricsDocument? {
        val videoId = query.videoId ?: resolveVideoId(query)
        if (videoId == null) return null
        val lyrics = client.lyrics(videoId) ?: return null
        if (lyrics.lines.isEmpty() && lyrics.plain.isNullOrBlank()) return null
        return LyricsDocument(
            trackKey = query.track.id,
            provider = id,
            lines = lyrics.lines.map { LyricLine(it.text, it.startMs, it.endMs) },
            plainLyrics = lyrics.plain.orEmpty(),
            instrumental = lyrics.lines.isEmpty() && lyrics.plain.isNullOrBlank(),
            sourceLabel = lyrics.sourceLabel ?: label
        )
    }

    private suspend fun resolveVideoId(query: LyricsQuery): String? {
        val track = query.track
        val page = client.search("${track.title} ${track.artist}", limit = 10)
        return LyricsMatcher.bestYtItem(page.allItems, track)?.videoId
    }
}
