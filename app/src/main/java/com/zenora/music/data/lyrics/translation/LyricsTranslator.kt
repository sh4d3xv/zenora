package com.zenora.music.data.lyrics.translation

import com.zenora.music.data.lyrics.LyricsDocument
import java.util.Locale

data class TranslatedLyrics(
    val trackKey: String,
    val targetLanguage: String,
    val providerLabel: String,
    /** Timed documents: translated text keyed by original line index. */
    val byLine: Map<Int, String> = emptyMap(),
    /** Plain documents: translated full text. */
    val plain: String? = null
)

interface LyricsTranslator {
    val id: String
    val label: String
    suspend fun translateLines(
        lines: List<String>,
        targetLanguage: String,
        model: String?
    ): List<String>

    suspend fun translateText(text: String, targetLanguage: String): String =
        translateLines(listOf(text), targetLanguage, null).firstOrNull().orEmpty()
}

class TranslationException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Maps common language names to DeepL's uppercase codes. */
object LanguageCodes {

    private val byName = mapOf(
        "indonesian" to "ID", "bahasa indonesia" to "ID", "id" to "ID",
        "english" to "EN", "en" to "EN",
        "japanese" to "JA", "ja" to "JA",
        "korean" to "KO", "ko" to "KO",
        "chinese" to "ZH", "zh" to "ZH",
        "spanish" to "ES", "es" to "ES",
        "french" to "FR", "fr" to "FR",
        "german" to "DE", "de" to "DE",
        "portuguese" to "PT", "pt" to "PT",
        "italian" to "IT", "it" to "IT",
        "russian" to "RU", "ru" to "RU",
        "arabic" to "AR", "ar" to "AR",
        "hindi" to "HI", "hi" to "HI",
        "thai" to "TH", "th" to "TH",
        "vietnamese" to "VI", "vi" to "VI",
        "turkish" to "TR", "tr" to "TR",
        "dutch" to "NL", "nl" to "NL",
        "polish" to "PL", "pl" to "PL",
        "ukrainian" to "UK", "uk" to "UK"
    )

    fun toDeepL(input: String): String {
        val clean = input.trim().lowercase(Locale.US)
        byName[clean]?.let { return it }
        if (clean.length == 2) return clean.uppercase(Locale.US)
        throw TranslationException("Unsupported DeepL target language: $input")
    }
}

fun LyricsDocument.translatableLines(): List<Pair<Int, String>> =
    lines.mapIndexedNotNull { index, line ->
        val text = line.text.trim()
        if (text.isBlank() || text == "♪") null else index to line.text
    }
