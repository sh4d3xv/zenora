package com.zenora.music.data.provider

import com.zenora.music.data.lyrics.LrcLibTrack
import com.zenora.music.data.remote.ytmusic.YtItem
import com.zenora.music.data.remote.ytmusic.YtItemType
import com.zenora.music.domain.model.Track
import com.zenora.music.domain.model.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsMatcherTest {

    private fun track(
        title: String = "Blinding Lights",
        artist: String = "The Weeknd",
        durationMs: Long = 200_000L
    ) = Track(
        id = "local:1",
        title = title,
        artist = artist,
        album = "After Hours",
        durationMs = durationMs,
        uri = "file:///music/1.mp3",
        artworkUri = null,
        source = TrackSource.LOCAL,
        externalUrl = null,
        playable = true,
        dateAdded = 0L,
        trackNumber = 1,
        genre = null
    )

    @Test
    fun normalizeStripsBracketsFeaturesAndPunctuation() {
        assertEquals(
            "song name",
            LyricsMatcher.normalize("Song Name (feat. Someone) [Remastered]!")
        )
    }

    @Test
    fun picksExactTitleAndArtist() {
        val items = listOf(
            YtItem(YtItemType.SONG, "Blinding Lights", "The Weeknd", videoId = "a"),
            YtItem(YtItemType.SONG, "Blinding Lights", "Cover Band", videoId = "b"),
            YtItem(YtItemType.VIDEO, "Blinding Lights (Live)", "The Weeknd", videoId = "c")
        )

        val best = LyricsMatcher.bestYtItem(items, track())

        assertEquals("a", best?.videoId)
    }

    @Test
    fun rejectsUnrelatedResults() {
        val items = listOf(
            YtItem(YtItemType.SONG, "Completely Different", "Nobody", videoId = "x")
        )
        assertNull(LyricsMatcher.bestYtItem(items, track()))
    }

    @Test
    fun prefersSyncedLrcLibCandidateWithMatchingDuration() {
        val candidates = listOf(
            LrcLibTrack(
                id = 1,
                trackName = "Blinding Lights",
                artistName = "The Weeknd",
                albumName = "",
                durationSeconds = 200.0,
                instrumental = false,
                plainLyrics = "plain",
                syncedLyrics = null
            ),
            LrcLibTrack(
                id = 2,
                trackName = "Blinding Lights",
                artistName = "The Weeknd",
                albumName = "",
                durationSeconds = 200.0,
                instrumental = false,
                plainLyrics = "plain",
                syncedLyrics = "[00:01.00] synced"
            )
        )

        val best = LyricsMatcher.bestLrcLib(candidates, track())

        assertEquals(2L, best?.id)
    }

    @Test
    fun scoreRewardsTitleArtistAndDuration() {
        val score = LyricsMatcher.score(
            title = "Blinding Lights",
            artist = "The Weeknd",
            durationMs = 200_500L,
            track = track()
        )
        assertTrue(score >= 9)
    }
}
