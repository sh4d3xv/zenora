package com.zenora.music.data.provider

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LrcRedLyricsProviderTest {

    private val provider = LrcRedLyricsProvider(OkHttpClient())

    private fun hit(
        title: String = "Song",
        artist: String = "Artist",
        duration: Double = 200.0,
        isrc: String? = "USABC1234567"
    ) = LrcRedLyricsProvider.Hit(
        isrc = isrc,
        title = title,
        artist = artist,
        duration = duration
    )

    @Test
    fun acceptsTheSameRecording() {
        val result = provider.best(
            hits = listOf(hit()),
            title = "Song",
            artist = "Artist",
            durationMs = 200_000L
        )
        assertEquals("USABC1234567", result?.isrc)
    }

    @Test
    fun rejectsADifferentVersionOfTheSameSong() {
        val result = provider.best(
            hits = listOf(hit(title = "Song (Live)")),
            title = "Song",
            artist = "Artist",
            durationMs = 200_000L
        )
        assertNull(result)
    }

    @Test
    fun rejectsAMismatchedLength() {
        val result = provider.best(
            hits = listOf(hit(duration = 260.0)),
            title = "Song",
            artist = "Artist",
            durationMs = 200_000L
        )
        assertNull(result)
    }

    @Test
    fun ignoresHitsWithoutAUsableIsrc() {
        val result = provider.best(
            hits = listOf(hit(isrc = "not-an-isrc")),
            title = "Song",
            artist = "Artist",
            durationMs = 200_000L
        )
        assertNull(result)
    }
}
