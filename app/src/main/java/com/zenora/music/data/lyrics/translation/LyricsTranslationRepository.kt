package com.zenora.music.data.lyrics.translation

import com.zenora.music.data.auth.TokenStore
import com.zenora.music.data.lyrics.LyricsDocument
import com.zenora.music.data.prefs.TranslationProvider
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Translates a resolved lyrics document through the user's chosen engine.
 *
 * Two credential paths exist:
 *  - the user's own DeepL/OpenAI key, stored encrypted on the device, or
 *  - the optional ZENORA backend, which holds the owner key so the APK never
 *    ships a billable secret.
 *
 * Translation stays opt-in: with neither path the repository fails with an
 * actionable message instead of guessing.
 */
@Singleton
class LyricsTranslationRepository @Inject constructor(
    private val deepL: DeepLTranslator,
    private val openAi: OpenAiTranslator,
    private val tokenStore: TokenStore,
    private val backendTranslation: BackendTranslationService
) {

    /** True when the user stored a personal key for [provider]. */
    fun hasUserKey(provider: TranslationProvider): Boolean = when (provider) {
        TranslationProvider.OFF -> false
        TranslationProvider.DEEPL -> !tokenStore.readTranslationKey("DEEPL").isNullOrBlank()
        TranslationProvider.OPENAI -> !tokenStore.readTranslationKey("OPENAI").isNullOrBlank()
    }

    /** True when translation can run at all, through either credential path. */
    suspend fun isAvailable(provider: TranslationProvider): Boolean = when (provider) {
        TranslationProvider.OFF -> false
        else -> hasUserKey(provider) || backendTranslation.isAvailable()
    }

    suspend fun translate(
        document: LyricsDocument,
        provider: TranslationProvider,
        targetLanguage: String,
        model: String
    ): Result<TranslatedLyrics> = runCatching {
        if (provider == TranslationProvider.OFF) {
            throw TranslationException(
                "Choose a translation provider in Settings → Lyrics translation."
            )
        }
        val target = targetLanguage.trim()
        if (target.isBlank()) {
            throw TranslationException("Choose a target language in Settings.")
        }

        val translator = resolveTranslator(provider)

        if (document.hasTimestamps) {
            val pairs = document.translatableLines()
            if (pairs.isEmpty()) {
                throw TranslationException("This track is instrumental — nothing to translate.")
            }
            val translated = translator.translateLines(
                lines = pairs.map { it.second },
                targetLanguage = target,
                model = model
            )
            if (translated.size != pairs.size) {
                throw TranslationException("Translation did not return every line.")
            }
            TranslatedLyrics(
                trackKey = document.trackKey,
                targetLanguage = target,
                providerLabel = translator.label,
                byLine = pairs.mapIndexed { index, pair -> pair.first to translated[index] }
                    .toMap()
            )
        } else {
            val plain = document.plainLyrics.trim()
            if (plain.isBlank()) {
                throw TranslationException("There is no lyric text to translate.")
            }
            TranslatedLyrics(
                trackKey = document.trackKey,
                targetLanguage = target,
                providerLabel = translator.label,
                plain = translator.translateText(plain, target)
            )
        }
    }

    private suspend fun resolveTranslator(provider: TranslationProvider): LyricsTranslator {
        if (hasUserKey(provider)) {
            return when (provider) {
                TranslationProvider.DEEPL -> deepL
                TranslationProvider.OPENAI -> openAi
                TranslationProvider.OFF -> throw TranslationException("Translation is disabled.")
            }
        }
        if (backendTranslation.isAvailable()) {
            val engine = when (provider) {
                TranslationProvider.DEEPL -> "deepl"
                TranslationProvider.OPENAI -> "openai"
                TranslationProvider.OFF -> "openai"
            }
            return ServerLyricsTranslator(backendTranslation, engine)
        }
        throw TranslationException("Add the API key for ${provider.name} in Settings.")
    }
}
