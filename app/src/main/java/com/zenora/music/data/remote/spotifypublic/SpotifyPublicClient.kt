package com.zenora.music.data.remote.spotifypublic

import com.zenora.music.data.local.dao.CatalogCacheDao
import com.zenora.music.data.local.entity.CatalogCacheEntity
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Public Spotify metadata via the embed player. Used for link resolution and
 * playlist import without requiring the user to connect an account. Account
 * features (liked songs, private playlists) still use the official Web API.
 */
@Singleton
class SpotifyPublicClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val catalogCacheDao: CatalogCacheDao
) {

    suspend fun resolve(input: String): SpotifyEntity = withContext(Dispatchers.IO) {
        val (type, id) = SpotifyEmbedParser.parseReference(input)
            ?: throw SpotifyPublicException(
                "Paste a Spotify track, album, playlist or artist link."
            )
        fetch(type.pathSegment, id)
    }

    suspend fun fetch(type: String, id: String): SpotifyEntity = withContext(Dispatchers.IO) {
        if (id.isBlank()) throw SpotifyPublicException("Spotify id is missing")

        val cacheKey = "spotify:$type:$id"
        val now = System.currentTimeMillis()
        val cached = runCatching { catalogCacheDao.get(cacheKey, now) }.getOrNull()
        if (cached != null) {
            SpotifyEmbedParser.parse(cached.payload)?.let { return@withContext it }
        }

        val request = Request.Builder()
            .url("https://open.spotify.com/embed/$type/$id")
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
            .get()
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                val html = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw SpotifyPublicException(
                        "Spotify returned ${response.code} for this link."
                    )
                }
                val entity = SpotifyEmbedParser.parse(html)
                    ?: throw SpotifyPublicException(
                        "This Spotify link is not publicly embeddable."
                    )
                runCatching {
                    catalogCacheDao.put(
                        CatalogCacheEntity(
                            key = cacheKey,
                            payload = html,
                            fetchedAt = now,
                            expiresAt = now + 6 * 60 * 60_000L
                        )
                    )
                }
                entity
            }
        } catch (error: SpotifyPublicException) {
            throw error
        } catch (error: IOException) {
            throw SpotifyPublicException("Spotify is unreachable right now.", error)
        }
    }

    private val SpotifyEntityType.pathSegment: String
        get() = when (this) {
            SpotifyEntityType.TRACK -> "track"
            SpotifyEntityType.ALBUM -> "album"
            SpotifyEntityType.PLAYLIST -> "playlist"
            SpotifyEntityType.ARTIST -> "artist"
            SpotifyEntityType.EPISODE -> "episode"
            SpotifyEntityType.SHOW -> "show"
            SpotifyEntityType.UNKNOWN -> "track"
        }

    private companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0 Safari/537.36"
    }
}
