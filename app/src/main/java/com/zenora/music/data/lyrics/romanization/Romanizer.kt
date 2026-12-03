/*
 * ZENORA — GPL-3.0
 * Romanization follows the approach used by BitChord/Metrolist lyric panels:
 * transliterate non-Latin scripts to Latin on device. No network call and no
 * text leaves the device.
 */
package com.zenora.music.data.lyrics.romanization

import android.icu.text.Transliterator
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

interface Romanizer {
    /** Latin reading of [text], or null when there is nothing to transliterate. */
    fun romanize(text: String): String?
}

/**
 * ICU-backed romanizer. Android ships ICU4J, so Han → pinyin, kana → romaji,
 * Hangul → Latin, Cyrillic/Arabic/Greek/Thai → Latin all work offline.
 *
 * Latin-only lines are left alone: transliterating them would strip accents
 * from French or Spanish lyrics for no benefit.
 */
@Singleton
class IcuRomanizer @Inject constructor() : Romanizer {

    private val cache = ConcurrentHashMap<String, Transliterator?>()

    override fun romanize(text: String): String? {
        val clean = text.trim()
        if (clean.isEmpty() || !NON_LATIN.containsMatchIn(clean)) return null
        val transliterator = cache.getOrPut(TRANSLITERATOR_ID) {
            runCatching { Transliterator.getInstance(TRANSLITERATOR_ID) }.getOrNull()
        } ?: return null
        return runCatching { transliterator.transliterate(clean) }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotBlank() && it != clean }
    }

    private companion object {
        const val TRANSLITERATOR_ID = "Any-Latin"
        val NON_LATIN = Regex(
            "[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\\p{IsHangul}" +
                "\\p{IsCyrillic}\\p{IsArabic}\\p{IsGreek}\\p{IsThai}\\p{IsDevanagari}]"
        )
    }
}
