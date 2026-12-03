/*
 * ZENORA — GPL-3.0
 * Adapted from BitChord's LrcRed.kt (GPL-3.0, commit a085ac6f). See NOTICE.md
 * for the change log.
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
 * lrc.red — Apple Music style TTML, per-syllable, filed by ISRC.
 *
 * When an ISRC is known the document is one request away and cannot be the
 * wrong edit. Without one, lrc.red's own free-text search is asked with title
 * and artist and the hits are matched here rather than trusted in order.
 */
@Singleton
class LrcRedLyricsProvider @Inject constructor(
    private val okHttpClient: OkHttpClient
) : LyricsProvider {

    override val id = "lrcred"
    override val label = "lrc.red"
    override val official = false

    override suspend fun fetch(query: LyricsQuery): LyricsDocument? {
        val track = query.track
        if (track.title.isBlank()) return null
        val hit = withContext(Dispatchers.IO) { search(track.title, track.artist, track.durationMs) }
            ?: return null
        val isrc = hit.isrc?.takeIf { ISRC.matches(it.uppercase(Locale.ROOT)) } ?: return null
        val raw = withContext(Dispatchers.IO) { download("$BASE/s/${isrc.uppercase(Locale.ROOT)}.ttml") }
            ?: return null
        if (!TtmlParser.looksLikeTtml(raw)) return null
        val document = TtmlParser.parse(
            trackKey = track.id,
            raw = raw,
            provider = id,
            sourceLabel = label
        )
        return document.takeIf { it.lines.isNotEmpty() }
    }

    private fun search(title: String, artist: String, durationMs: Long): Hit? {
        val url = "${BASE}search.json".toHttpUrl().newBuilder()
            .addQueryParameter("q", "$title $artist".trim())
            .build()
        val body = download(url.toString()) ?: return null
        val root = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() ?: return null
        val hits = root.getAsJsonArray("hits")?.mapNotNull { element ->
            val row = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            Hit(
                isrc = row.string("isrc"),
                title = row.string("title"),
                artist = row.string("artist"),
                duration = row.get("duration")?.takeIf { it.isJsonPrimitive }?.asDouble
            )
        }.orEmpty()
        return best(hits, title, artist, durationMs)
    }

    /**
     * A hit is accepted only when every test passes: same core title, same
     * version words, a shared credited artist and a length within tolerance.
     * The wrong words scrolling in time with the right song is worse than a
     * miss that lets the next provider answer.
     */
    internal fun best(hits: List<Hit>, title: String, artist: String, durationMs: Long): Hit? {
        val wantedTitle = coreOf(title)
        val wantedVersion = versionOf(title)
        val wantedArtists = artistsOf(artist)
        val seconds = durationMs / 1000.0

        fun distance(hit: Hit): Double =
            if (durationMs > 0 && hit.duration != null) abs(hit.duration - seconds) else 0.0

        return hits
            .filter { hit ->
                val name = hit.title ?: return@filter false
                hit.isrc?.let { ISRC.matches(it.uppercase(Locale.ROOT)) } == true &&
                    coreOf(name) == wantedTitle &&
                    versionOf(name) == wantedVersion &&
                    (wantedArtists.isEmpty() || artistsOf(hit.artist.orEmpty()).any { it in wantedArtists }) &&
                    distance(hit) <= DURATION_TOLERANCE_SECONDS
            }
            .minByOrNull(::distance)
    }

    private fun coreOf(title: String): String =
        normalized(title.replace(BRACKETED, " ").substringBefore(" - "))
            .ifEmpty { normalized(title) }

    private fun versionOf(title: String): Set<String> {
        val extras = BRACKETED.findAll(title).joinToString(" ") { it.value } +
            " " + title.substringAfter(" - ", "")
        return normalized(extras).split(' ').filter { it in VERSION_WORDS }.toSet()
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
                val body = response.body?.string().orEmpty()
                body.takeIf { it.length <= MAX_RESPONSE_CHARS }
            }
        } catch (error: IOException) {
            throw LyricsUnavailable("lrc.red is unreachable right now.", error)
        }
    }

    private fun com.google.gson.JsonObject.string(name: String): String? =
        get(name)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }

    internal data class Hit(
        val isrc: String?,
        val title: String?,
        val artist: String?,
        val duration: Double?
    )

    private companion object {
        const val BASE = "https://lrc.red/"
        const val DURATION_TOLERANCE_SECONDS = 3.0
        const val MAX_RESPONSE_CHARS = 1_048_576
        const val USER_AGENT = "ZENORA/1.4 (Android; +https://github.com/sh4d3xv/zenora)"
        val ISRC = Regex("""[A-Z]{2}[A-Z0-9]{3}\d{7}""")
        val BRACKETED = Regex("""[(\[][^)\]]*[)\]]""")
        val COMBINING_MARKS = Regex("""\p{Mn}+""")
        val WHITESPACE = Regex("""\s+""")
        val ARTIST_SEPARATORS = Regex(
            """\s*(?:,|&|;|/|\s+and\s+|\s+x\s+|\s+with\s+|\s+feat\.?\s+|\s+ft\.?\s+)\s*""",
            RegexOption.IGNORE_CASE
        )
        val VERSION_WORDS = setOf(
            "live", "remix", "remixed", "mix", "acoustic", "unplugged", "instrumental",
            "karaoke", "cappella", "acapella", "demo", "edit", "version", "cover",
            "sped", "slowed", "reverb", "nightcore", "lofi", "orchestral", "extended"
        )
    }
}
