/*
 * ZENORA — GPL-3.0
 * Adapted from BitChord's BiniLyrics.kt (GPL-3.0, commit a085ac6f). See
 * NOTICE.md for the change log.
 */
package com.zenora.music.data.provider

import com.google.gson.JsonParser
import com.zenora.music.data.lyrics.LyricsDocument
import com.zenora.music.data.lyrics.LyricsUnavailable
import com.zenora.music.data.lyrics.format.TtmlParser
import java.io.IOException
import java.text.Normalizer
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Apple Music TTML from the Binimum host. The catalogue overlaps BetterLyrics,
 * but its matcher finds releases BetterLyrics misses and it reports the ISRC
 * of the recording it matched.
 */
@Singleton
class BiniLyricsProvider @Inject constructor(
    private val okHttpClient: OkHttpClient
) : LyricsProvider {

    override val id = "bini"
    override val label = "BiniLyrics"
    override val official = false

    override suspend fun fetch(query: LyricsQuery): LyricsDocument? {
        val track = query.track
        if (track.title.isBlank()) return null
        val hit = withContext(Dispatchers.IO) { search(track.title, track.artist, track.album, track.durationMs) }
            ?: return null
        val url = hit.lyricsUrl?.takeIf { it.isNotBlank() } ?: return null
        val raw = withContext(Dispatchers.IO) { download(url) } ?: return null
        if (!TtmlParser.looksLikeTtml(raw)) return null
        val document = TtmlParser.parse(track.id, raw, id, label)
        return document.takeIf { it.lines.isNotEmpty() }
    }

    private fun search(title: String, artist: String, album: String?, durationMs: Long): Hit? {
        val url = BASE.toHttpUrl().newBuilder()
            .addQueryParameter("track", title)
            .addQueryParameter("artist", artist)
            .apply {
                if (!album.isNullOrBlank()) addQueryParameter("album", album)
                val seconds = durationMs / 1_000
                if (seconds > 0) addQueryParameter("duration", seconds.toString())
            }
            .build()
        val body = download(url.toString()) ?: return null
        val root = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() ?: return null
        val results = root.getAsJsonArray("results")?.mapNotNull { element ->
            val row = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            Hit(
                trackName = row.string("track_name"),
                artistName = row.string("artist_name"),
                duration = row.get("duration")?.takeIf { it.isJsonPrimitive }?.asInt,
                isrc = row.string("isrc"),
                lyricsUrl = row.string("lyricsUrl") ?: row.string("lyrics_url")
            )
        }.orEmpty()
        return best(results, title, artist, durationMs)
    }

    private fun best(results: List<Hit>, title: String, artist: String, durationMs: Long): Hit? {
        val wantedTitle = normalized(title.replace(BRACKETED, " ").substringBefore(" - "))
        val wantedArtists = artistsOf(artist)
        val seconds = durationMs / 1000.0
        return results
            .filter { hit ->
                val name = hit.trackName ?: return@filter false
                hit.lyricsUrl?.isNotBlank() == true &&
                    normalized(name.replace(BRACKETED, " ").substringBefore(" - ")) == wantedTitle &&
                    (wantedArtists.isEmpty() || artistsOf(hit.artistName.orEmpty()).any { it in wantedArtists }) &&
                    (durationMs <= 0 || hit.duration == null || abs(hit.duration - seconds) <= DURATION_TOLERANCE_SECONDS)
            }
            .minByOrNull { hit ->
                if (durationMs > 0 && hit.duration != null) abs(hit.duration - seconds) else 0.0
            }
    }

    private fun artistsOf(artist: String): Set<String> =
        artist.split(ARTIST_SEPARATORS).map(::normalized).filter { it.isNotEmpty() }.toSet()

    private fun normalized(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(COMBINING_MARKS, "")
            .lowercase(Locale.ROOT)
            .map { if (it.isLetterOrDigit()) it else ' ' }
            .joinToString("")
            .replace(WHITESPACE, " ")
            .trim()

    private fun download(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .get()
            .build()
        return try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                response.body?.string()?.takeIf { it.length <= MAX_RESPONSE_CHARS }
            }
        } catch (error: IOException) {
            throw LyricsUnavailable("BiniLyrics is unreachable right now.", error)
        }
    }

    private fun com.google.gson.JsonObject.string(name: String): String? =
        get(name)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }

    private data class Hit(
        val trackName: String?,
        val artistName: String?,
        val duration: Int?,
        val isrc: String?,
        val lyricsUrl: String?
    )

    private companion object {
        const val BASE = "https://lyrics-api.binimum.org/"
        const val DURATION_TOLERANCE_SECONDS = 5.0
        const val MAX_RESPONSE_CHARS = 1_048_576
        const val USER_AGENT = "ZENORA/1.4 (Android; +https://github.com/sh4d3xv/zenora)"
        val BRACKETED = Regex("""[(\[][^)\]]*[)\]]""")
        val COMBINING_MARKS = Regex("""\p{Mn}+""")
        val WHITESPACE = Regex("""\s+""")
        val ARTIST_SEPARATORS = Regex(
            """\s*(?:,|&|;|/|\s+and\s+|\s+x\s+|\s+with\s+|\s+feat\.?\s+|\s+ft\.?\s+)\s*""",
            RegexOption.IGNORE_CASE
        )
    }
}
