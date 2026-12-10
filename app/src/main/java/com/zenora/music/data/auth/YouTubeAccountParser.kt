package com.zenora.music.data.auth

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive

/** Name and channel details read from the signed-in account menu. */
data class YouTubeAccountInfo(
    val name: String,
    val email: String? = null,
    val channelHandle: String? = null,
    val thumbnailUrl: String? = null
)

/**
 * Reads the account header out of an InnerTube `account/account_menu`
 * response. The document is deeply nested and Google reorders fields freely,
 * so this walks the tree for `activeAccountHeaderRenderer` instead of pinning
 * an exact path.
 */
object YouTubeAccountParser {

    fun parse(raw: String): YouTubeAccountInfo? =
        runCatching { JsonParser.parseString(raw) }.getOrNull()?.let(::parse)

    fun parse(root: JsonElement): YouTubeAccountInfo? {
        val header = root.findObject("activeAccountHeaderRenderer") ?: return null
        val name = header.textFromRuns("accountName")?.trim().orEmpty()
        if (name.isEmpty()) return null
        return YouTubeAccountInfo(
            name = name,
            email = header.textFromRuns("email")?.takeIf { it.isNotBlank() },
            channelHandle = header.textFromRuns("channelHandle")?.takeIf { it.isNotBlank() },
            thumbnailUrl = header.thumbnailUrl()
        )
    }

    private fun JsonElement.findObject(key: String): JsonObject? = when (this) {
        is JsonObject -> (get(key) as? JsonObject)
            ?: entrySet().firstNotNullOfOrNull { it.value.findObject(key) }

        is JsonArray -> firstNotNullOfOrNull { it.findObject(key) }
        else -> null
    }

    private fun JsonObject.textFromRuns(key: String): String? {
        val holder = this[key] as? JsonObject ?: return null
        val runs = holder["runs"] as? JsonArray ?: return null
        return runs.mapNotNull { element ->
            ((element as? JsonObject)?.get("text") as? JsonPrimitive)?.asString
        }.joinToString("").takeIf { it.isNotBlank() }
    }

    private fun JsonObject.thumbnailUrl(): String? {
        val thumbnails = (this["accountPhoto"] as? JsonObject)
            ?.get("thumbnails") as? JsonArray
            ?: return null
        return thumbnails.mapNotNull { element ->
            val url = ((element as? JsonObject)?.get("url") as? JsonPrimitive)?.asString
            url?.takeIf { it.isNotBlank() }
        }.lastOrNull()
    }
}
