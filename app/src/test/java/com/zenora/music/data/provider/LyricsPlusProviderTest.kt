package com.zenora.music.data.provider

import com.google.gson.JsonParser
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsPlusProviderTest {

    private val provider = LyricsPlusProvider(OkHttpClient())

    @Test
    fun gluesSyllablesIntoWordsUsingTheTrailingSpace() {
        val array = JsonParser.parseString(
            """
            [
              {"text":"Hel","time":1000,"duration":200},
              {"text":"lo ","time":1200,"duration":300},
              {"text":"world","time":2000,"duration":400}
            ]
            """.trimIndent()
        ).asJsonArray

        val words = provider.mergeSyllables(array)

        assertEquals(2, words.size)
        assertEquals("Hello", words[0].text)
        assertEquals(1000L, words[0].startMs)
        assertEquals(1500L, words[0].endMs)
        assertEquals("world", words[1].text)
        assertEquals(2000L, words[1].startMs)
        assertEquals(2400L, words[1].endMs)
    }

    @Test
    fun emptyPayloadHasNoWords() {
        assertTrue(provider.mergeSyllables(null).isEmpty())
    }
}
