package com.zenora.music.data.remote.spotifypublic

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.zenora.music.data.remote.ytmusic.arr
import com.zenora.music.data.remote.ytmusic.obj
import com.zenora.music.data.remote.ytmusic.str

/**
 * Parses the public Spotify embed payload.
 *
 * Spotify's anonymous catalogue API now rejects third-party token requests
 * (HTTP 400, "usage of this endpoint is not permitted"), so ZENORA reads the
 * same public metadata the official embed player exposes: title, artists,
 * artwork, duration, 30s preview and up to 50 playlist/album tracks.
 * No account, cookie or client secret is involved.
 */
object SpotifyEmbedParser {

    private val NEXT_DATA = Regex(
        """<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""",
        RegexOption.DOT_MATCHES_ALL
    )

    fun extractEntityJson(html: String): JsonObject? {
        val raw = NEXT_DATA.find(html)?.groupValues?.getOrNull(1) ?: return null
        val root = runCatching { JsonParser.parseString(raw) }.getOrNull() ?: return null
        return root.asJsonObject
            .obj("props")?.obj("pageProps")?.obj("state")?.obj("data")?.obj("entity")
    }

    fun parse(html: String): SpotifyEntity? {
        val entity = extractEntityJson(html) ?: return null
        return parseEntity(entity)
    }

    fun parseEntity(entity: JsonObject): SpotifyEntity {
        val type = when (entity.str("type")?.lowercase()) {
            "track" -> SpotifyEntityType.TRACK
            "album" -> SpotifyEntityType.ALBUM
            "playlist" -> SpotifyEntityType.PLAYLIST
            "artist" -> SpotifyEntityType.ARTIST
            "episode" -> SpotifyEntityType.EPISODE
            "show", "podcast" -> SpotifyEntityType.SHOW
            else -> SpotifyEntityType.UNKNOWN
        }

        val uri = entity.str("uri").orEmpty()
        val id = entity.str("id")
            ?: uri.split(":").getOrNull(2)
            ?: ""

        val artists = entity.arr("artists")
            ?.mapNotNull { it.takeIf { e -> e.isJsonObject }?.asJsonObject?.str("name") }
            .orEmpty()

        val title = entity.str("title")
            ?: entity.str("name")
            ?: ""

        val subtitle = when {
            artists.isNotEmpty() -> artists.joinToString(", ")
            else -> entity.str("subtitle").orEmpty()
        }

        val artwork = entity.obj("visualIdentity")
            ?.arr("image")
            ?.mapNotNull { image -> image.takeIf { it.isJsonObject }?.asJsonObject?.str("url") }
            ?.lastOrNull()
            ?: entity.obj("coverArt")
                ?.arr("sources")
                ?.mapNotNull { it.takeIf { e -> e.isJsonObject }?.asJsonObject?.str("url") }
                ?.lastOrNull()

        val tracks = entity.arr("trackList")
            ?.mapNotNull { it.takeIf { e -> e.isJsonObject }?.asJsonObject }
            ?.map { parseTrack(it, artwork) }
            .orEmpty()

        val externalUrl = when (type) {
            SpotifyEntityType.TRACK -> "https://open.spotify.com/track/$id"
            SpotifyEntityType.ALBUM -> "https://open.spotify.com/album/$id"
            SpotifyEntityType.PLAYLIST -> "https://open.spotify.com/playlist/$id"
            SpotifyEntityType.ARTIST -> "https://open.spotify.com/artist/$id"
            SpotifyEntityType.EPISODE -> "https://open.spotify.com/episode/$id"
            SpotifyEntityType.SHOW -> "https://open.spotify.com/show/$id"
            SpotifyEntityType.UNKNOWN -> uri.ifBlank { "https://open.spotify.com" }
        }

        return SpotifyEntity(
            type = type,
            id = id,
            title = title,
            subtitle = subtitle,
            description = entity.str("description").orEmpty(),
            artworkUrl = artwork,
            durationMs = entity.get("duration")?.takeIf { it.isJsonPrimitive }?.asLong ?: 0L,
            previewUrl = entity.obj("audioPreview")?.str("url"),
            tracks = tracks,
            externalUrl = externalUrl
        )
    }

    private fun parseTrack(track: JsonObject, fallbackArtwork: String?): SpotifyEmbedTrack {
        val uri = track.str("uri").orEmpty()
        val id = uri.split(":").getOrNull(2) ?: uri
        return SpotifyEmbedTrack(
            id = id,
            title = track.str("title") ?: track.str("name").orEmpty(),
            artist = track.str("subtitle").orEmpty(),
            durationMs = track.get("duration")?.takeIf { it.isJsonPrimitive }?.asLong ?: 0L,
            previewUrl = track.obj("audioPreview")?.str("url"),
            artworkUrl = fallbackArtwork
        )
    }

    /**
     * Accepts `https://open.spotify.com/track/<id>`, `spotify:track:<id>`,
     * embed URLs and bare `track/<id>` fragments.
     */
    fun parseReference(input: String): Pair<SpotifyEntityType, String>? {
        val clean = input.trim()
        if (clean.isEmpty()) return null

        val uriMatch = Regex("""spotify:(track|album|playlist|artist|episode|show):([A-Za-z0-9]+)""")
            .find(clean)
        if (uriMatch != null) {
            return typeOf(uriMatch.groupValues[1]) to uriMatch.groupValues[2]
        }

        val urlMatch = Regex(
            """open\.spotify\.com/(?:intl-[a-z-]+/)?(?:embed/)?(track|album|playlist|artist|episode|show)/([A-Za-z0-9]+)"""
        ).find(clean)
        if (urlMatch != null) {
            return typeOf(urlMatch.groupValues[1]) to urlMatch.groupValues[2]
        }

        val bare = Regex("""^(track|album|playlist|artist|episode|show)/([A-Za-z0-9]+)$""")
            .find(clean)
        if (bare != null) {
            return typeOf(bare.groupValues[1]) to bare.groupValues[2]
        }
        return null
    }

    private fun typeOf(raw: String): SpotifyEntityType = when (raw) {
        "track" -> SpotifyEntityType.TRACK
        "album" -> SpotifyEntityType.ALBUM
        "playlist" -> SpotifyEntityType.PLAYLIST
        "artist" -> SpotifyEntityType.ARTIST
        "episode" -> SpotifyEntityType.EPISODE
        "show" -> SpotifyEntityType.SHOW
        else -> SpotifyEntityType.UNKNOWN
    }
}

internal fun JsonElement.asObjectOrNull(): JsonObject? =
    takeIf { it.isJsonObject }?.asJsonObject

internal fun JsonObject.obj(key: String): JsonObject? =
    get(key)?.takeIf { it.isJsonObject }?.asJsonObject

internal fun JsonObject.arr(key: String): JsonArray? =
    get(key)?.takeIf { it.isJsonArray }?.asJsonArray

internal fun JsonObject.str(key: String): String? =
    get(key)?.takeIf { it.isJsonPrimitive }?.asString
