package com.zenora.music.data.lyrics.translation

import com.google.gson.JsonParser
import com.zenora.music.data.auth.TokenStore
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * DeepL translation (official API). The user supplies their own key in
 * Settings; it is stored in EncryptedSharedPreferences and never logged.
 */
@Singleton
class DeepLTranslator @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val tokenStore: TokenStore
) : LyricsTranslator {

    override val id = "DEEPL"
    override val label = "DeepL"

    override suspend fun translateLines(
        lines: List<String>,
        targetLanguage: String,
        model: String?
    ): List<String> = withContext(Dispatchers.IO) {
        if (lines.isEmpty()) return@withContext emptyList()
        val apiKey = tokenStore.readTranslationKey(id)?.takeIf { it.isNotBlank() }
            ?: throw TranslationException(
            "Add a DeepL API key in Settings → Lyrics translation."
        )
        val target = LanguageCodes.toDeepL(targetLanguage)
        val form = FormBody.Builder()
            .add("auth_key", apiKey)
            .add("target_lang", target)
            .add("preserve_formatting", "1")
        lines.forEach { form.add("text", it) }

        val request = Request.Builder()
            .url(endpoint(apiKey))
            .post(form.build())
            .header("Accept", "application/json")
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw TranslationException(
                        "DeepL rejected the request (${response.code})."
                    )
                }
                val root = JsonParser.parseString(body)
                val translations = root.asJsonObject
                    .getAsJsonArray("translations")
                    ?.mapNotNull { element ->
                        element.takeIf { it.isJsonObject }
                            ?.asJsonObject
                            ?.get("text")
                            ?.takeIf { it.isJsonPrimitive }
                            ?.asString
                    }
                    .orEmpty()
                if (translations.size != lines.size) {
                    throw TranslationException("DeepL returned an incomplete translation.")
                }
                translations
            }
        } catch (error: TranslationException) {
            throw error
        } catch (error: IOException) {
            throw TranslationException("DeepL is unreachable right now.", error)
        }
    }

    private fun endpoint(key: String): String =
        if (key.trim().endsWith(":fx")) {
            "https://api-free.deepl.com/v2/translate"
        } else {
            "https://api.deepl.com/v2/translate"
        }
}
