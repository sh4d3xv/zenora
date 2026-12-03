package com.zenora.music.data.provider

import com.zenora.music.data.lyrics.LrcLibTrack
import com.zenora.music.data.remote.ytmusic.YtItem
import com.zenora.music.data.remote.ytmusic.YtItemType
import com.zenora.music.domain.model.Track
import kotlin.math.abs

/**
 * Metadata matching shared by lyric providers. Pure functions so the scoring
 * rules can be unit-tested without network access.
 */
object LyricsMatcher {

    fun normalize(value: String): String = value
        .lowercase()
        .replace(Regex("""\s*[\(\[].*?[\)\]]"""), " ")
        .replace(Regex("""\b(feat|ft|featuring)\b.*$"""), " ")
        .replace(Regex("""[^\p{L}\p{N} ]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()

    /** Best YouTube Music result for a track, or null when nothing is close. */
    fun bestYtItem(items: List<YtItem>, track: Track): YtItem? {
        val title = normalize(track.title)
        val artist = normalize(track.artist)
        return items
            .filter {
                it.videoId != null &&
                    (it.type == YtItemType.SONG || it.type == YtItemType.VIDEO)
            }
            .map { item -> item to score(item.title, item.subtitle, item.durationMs, track) }
            .filter { it.second >= 5 }
            .maxByOrNull { it.second }
            ?.first
    }

    /** Best LRCLIB candidate, preferring synchronized entries. */
    fun bestLrcLib(candidates: List<LrcLibTrack>, track: Track): LrcLibTrack? =
        candidates
            .filter { it.syncedLyrics != null || !it.plainLyrics.isNullOrBlank() }
            .map { candidate -> candidate to scoreLrcLib(candidate, track) }
            .maxByOrNull { it.second }
            ?.takeIf { it.second >= 4 }
            ?.first

    fun score(title: String, artist: String, durationMs: Long, track: Track): Int {
        val wantedTitle = normalize(track.title)
        val wantedArtist = normalize(track.artist)
        val candidateTitle = normalize(title)
        val candidateArtist = normalize(artist)
        var score = 0
        if (candidateTitle == wantedTitle) score += 4
        else if (candidateTitle.contains(wantedTitle) || wantedTitle.contains(candidateTitle)) {
            score += 2
        }
        if (wantedArtist.isNotBlank() && candidateArtist.contains(wantedArtist)) score += 3
        if (track.durationMs > 0 && durationMs > 0) {
            val delta = abs(track.durationMs - durationMs)
            if (delta < 3_000) score += 2 else if (delta < 10_000) score += 1
        }
        return score
    }

    fun scoreLrcLib(candidate: LrcLibTrack, track: Track): Int {
        val title = normalize(track.title)
        val artist = normalize(track.artist)
        var score = 0
        if (normalize(candidate.trackName) == title) score += 4
        val candidateArtist = normalize(candidate.artistName)
        if (candidateArtist.contains(artist) || artist.contains(candidateArtist)) score += 3
        if (track.durationMs > 0 && candidate.durationSeconds > 0) {
            val delta = abs(track.durationMs - (candidate.durationSeconds * 1000).toLong())
            if (delta < 2_500) score += 3 else if (delta < 8_000) score += 1
        }
        if (candidate.syncedLyrics != null) score += 2
        return score
    }
}
