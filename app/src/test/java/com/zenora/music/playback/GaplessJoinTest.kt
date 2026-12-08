package com.zenora.music.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GaplessJoinTest {

    @Test
    fun `consecutive tracks of the same album are a gapless join`() {
        assertTrue(
            FadeAudio.continuesAlbum(
                previousAlbum = "Random Access Memories",
                previousTrack = 3,
                nextAlbum = "Random Access Memories",
                nextTrack = 4
            )
        )
    }

    @Test
    fun `album titles are compared case-insensitively`() {
        assertTrue(
            FadeAudio.continuesAlbum(
                previousAlbum = "abbey road",
                previousTrack = 1,
                nextAlbum = "  Abbey Road ",
                nextTrack = 2
            )
        )
    }

    @Test
    fun `different albums never qualify`() {
        assertFalse(
            FadeAudio.continuesAlbum(
                previousAlbum = "Kid A",
                previousTrack = 10,
                nextAlbum = "Amnesiac",
                nextTrack = 1
            )
        )
    }

    @Test
    fun `a skipped track number is not a continuation`() {
        assertFalse(
            FadeAudio.continuesAlbum(
                previousAlbum = "In Rainbows",
                previousTrack = 2,
                nextAlbum = "In Rainbows",
                nextTrack = 5
            )
        )
    }

    @Test
    fun `missing album or numbering never fades dry`() {
        assertFalse(FadeAudio.continuesAlbum(null, 1, "X", 2))
        assertFalse(FadeAudio.continuesAlbum("", 1, "", 2))
        assertFalse(FadeAudio.continuesAlbum("X", null, "X", 1))
        assertFalse(FadeAudio.continuesAlbum("X", 1, "X", null))
    }

    @Test
    fun `same number twice is not a continuation`() {
        assertFalse(FadeAudio.continuesAlbum("X", 4, "X", 4))
        assertFalse(FadeAudio.continuesAlbum("X", 4, "X", 3))
    }
}
