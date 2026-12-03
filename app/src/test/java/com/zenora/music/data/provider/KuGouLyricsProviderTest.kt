package com.zenora.music.data.provider

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KuGouLyricsProviderTest {

    private val provider = KuGouLyricsProvider(OkHttpClient())

    @Test
    fun stripsLeadingCreditsButKeepsSungLines() {
        val raw = """
            [00:00.00]作词: Someone
            [00:01.00]作曲: Someone Else
            [00:02.00]First line
            [00:03.00]Second line
            [00:04.00]Third line
        """.trimIndent()

        assertEquals(
            "[00:02.00]First line\n[00:03.00]Second line\n[00:04.00]Third line",
            provider.run { raw.stripCredits() }
        )
    }

    @Test
    fun detectsInstrumentalNotice() {
        assertTrue(
            provider.run {
                "[00:00.00]纯音乐，请欣赏\n[00:10.00]纯音乐，请欣赏".isInstrumentalNotice()
            }
        )
        assertFalse(provider.run { "[00:00.00]Hello".isInstrumentalNotice() })
    }
}
