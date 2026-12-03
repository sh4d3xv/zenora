package com.zenora.music.data.lyrics.translation

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.zenora.music.data.auth.TokenStore
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * OpenAI-compatible chat completion translator. Works with OpenAI,
 * OpenRouter, Groq, Gemini's OpenAI endpoint or any compatible gateway —
 * the user chooses the base URL and model, and supplies their own key.
 */
@Singleton
class OpenAiTranslator @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val gson: Gson,
    private val tokenStore: TokenStore
) : LyricsTranslator {

    override val id = "OPENAI"
    override val label = "OpenAI-compatible"

    override suspend fun translateLines(
        lines: List<String>,
        targetLanguage: String,
        model: String?
    ): List<String> = withContext(Dispatchers.IO) {
        if (lines.isEmpty()) return@withContext emptyList()
        val apiKey = tokenStore.readTranslationKey(id)?.takeIf { it.isNotBlank() }
            ?: throw TranslationException(
                "Add an API key for the OpenAI-compatible provider in Settings."
            )
        val base = (tokenStore.readTranslationBaseUrl()?.takeIf { it.isNotBlank() }
            ?: DEFAULT_BASE).trimEnd('/')
        val chosenModel = model?.takeIf { it.isNotBlank() } ?: "gpt-4o-mini"

        val payload = JsonObject().apply {
            addProperty("model", chosenModel)
            addProperty("temperature", 0)
            add("messages", JsonArray().apply {
                add(JsonObject().apply {
                    addProperty("role", "system")
                    addProperty("content", systemPrompt(targetLanguage))
                })
                add(JsonObject().apply {
                    addProperty("role", "user")
                    addProperty("content", gson.toJson(lines))
                })
            })
        }

        val request = Request.Builder()
            .url("$base/chat/completions")
            .post(gson.toJson(payload).toRequestBody(JSON))
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw TranslationException(
                        "Translation provider rejected the request (${response.code})."
                    )
                }
                val content = JsonParser.parseString(body)
                    .asJsonObject
                    .getAsJsonArray("choices")
                    ?.firstOrNull()
                    ?.takeIf { it.isJsonObject }
                    ?.asJsonObject
                    ?.getAsJsonObject("message")
                    ?.get("content")
                    ?.takeIf { it.isJsonPrimitive }
                    ?.asString
                    ?: throw TranslationException("Translation provider returned no text.")

                val translated = parseArray(content)
                if (translated.size != lines.size) {
                    throw TranslationException(
                        "Translation provider returned ${translated.size} lines for ${lines.size}."
                    )
                }
                translated
            }
        } catch (error: TranslationException) {
            throw error
        } catch (error: IOException) {
            throw TranslationException("Translation provider is unreachable.", error)
        } catch (error: Exception) {
            throw TranslationException("Could not read the translation response.", error)
        }
    }

    private fun systemPrompt(targetLanguage: String): String =
        "You are a professional lyric translator. Translate every line of the " +
            "provided JSON array into $targetLanguage. Keep the same number of " +
            "elements and the same order. Preserve names, places and repeated " +
            "choruses. Do not add explanations, romanization or commentary. " +
            "Reply with a single JSON array of strings only."

    /** Accepts a bare array or an array wrapped in prose / code fences. */
    fun parseArray(raw: String): List<String> = TranslationJson.parseArray(raw)

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
        const val DEFAULT_BASE = "https://api.openai.com/v1"
    }
}
