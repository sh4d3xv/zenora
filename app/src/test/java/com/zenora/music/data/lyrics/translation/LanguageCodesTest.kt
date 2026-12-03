package com.zenora.music.data.lyrics.translation

import org.junit.Assert.assertEquals
import org.junit.Test

class LanguageCodesTest {

    @Test
    fun mapsNamesToDeepLCodes() {
        assertEquals("ID", LanguageCodes.toDeepL("Indonesian"))
        assertEquals("EN", LanguageCodes.toDeepL("english"))
        assertEquals("JA", LanguageCodes.toDeepL("Japanese"))
    }

    @Test
    fun acceptsTwoLetterCodes() {
        assertEquals("FR", LanguageCodes.toDeepL("fr"))
    }

    @Test(expected = TranslationException::class)
    fun rejectsUnknownNames() {
        LanguageCodes.toDeepL("Klingon")
    }
}
