package com.zenora.music.data.lyrics.translation

import org.junit.Assert.assertEquals
import org.junit.Test

class TranslationJsonTest {

    @Test
    fun parsesBareArray() {
        assertEquals(
            listOf("Halo", "Dunia"),
            TranslationJson.parseArray("""["Halo","Dunia"]""")
        )
    }

    @Test
    fun parsesArrayInsideProseAndFences() {
        val raw = """
            Here is the translation:
            ```json
            ["Halo", "Dunia"]
            ```
            Hope that helps.
        """.trimIndent()
        assertEquals(listOf("Halo", "Dunia"), TranslationJson.parseArray(raw))
    }

    @Test(expected = TranslationException::class)
    fun rejectsTextWithoutArray() {
        TranslationJson.parseArray("I cannot translate that.")
    }

    @Test(expected = TranslationException::class)
    fun rejectsMalformedJson() {
        TranslationJson.parseArray("[Halo, Dunia")
    }
}
