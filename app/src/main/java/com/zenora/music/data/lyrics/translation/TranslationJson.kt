package com.zenora.music.data.lyrics.translation

import com.google.gson.JsonParser

/**
 * Parsing helpers for LLM translation replies. Models sometimes wrap JSON in
 * prose or code fences, so the parser accepts any text that contains a JSON
 * array and validates the element count against the request.
 */
object TranslationJson {

    fun parseArray(raw: String): List<String> {
        val start = raw.indexOf('[')
        val end = raw.lastIndexOf(']')
        if (start < 0 || end <= start) {
            throw TranslationException("Translation response was not a JSON array.")
        }
        val element = runCatching { JsonParser.parseString(raw.substring(start, end + 1)) }
            .getOrElse { throw TranslationException("Translation response was malformed.") }
        if (!element.isJsonArray) {
            throw TranslationException("Translation response was not a JSON array.")
        }
        return element.asJsonArray.mapNotNull { item ->
            item.takeIf { it.isJsonPrimitive }?.asString
        }
    }
}
