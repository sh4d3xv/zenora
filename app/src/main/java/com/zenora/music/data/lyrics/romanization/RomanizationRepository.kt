package com.zenora.music.data.lyrics.romanization

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.zenora.music.data.local.dao.LyricsDao
import com.zenora.music.data.lyrics.LyricsDocument
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class RomanizedLyrics(
    val trackKey: String,
    /** Timed documents: romanized text keyed by original line index. */
    val byLine: Map<Int, String> = emptyMap(),
    /** Plain documents: romanized full text. */
    val plain: String? = null
)

class RomanizationException(message: String) : Exception(message)

/**
 * On-device romanization with the result cached in `lyrics_cache`, aligned by
 * line index with the original document. Cache reads are instant and offline,
 * so reopening a track does not transliterate the whole song again.
 */
@Singleton
class RomanizationRepository @Inject constructor(
    private val lyricsDao: LyricsDao,
    private val romanizer: Romanizer,
    private val gson: Gson
) {

    suspend fun cached(trackKey: String): RomanizedLyrics? {
        val row = lyricsDao.get(trackKey) ?: return null
        val json = row.romanizationJson?.takeIf { it.isNotBlank() } ?: return null
        val values = decode(json) ?: return null
        val byLine = values.mapIndexedNotNull { index, value ->
            value?.takeIf { it.isNotBlank() }?.let { index to it }
        }.toMap()
        return if (byLine.isEmpty()) null else RomanizedLyrics(trackKey, byLine)
    }

    suspend fun romanize(document: LyricsDocument): Result<RomanizedLyrics> = runCatching {
        if (document.hasTimestamps) {
            val byLine = document.lines.mapIndexedNotNull { index, line ->
                romanizer.romanize(line.text)?.let { index to it }
            }.toMap()
            if (byLine.isEmpty()) {
                throw RomanizationException(
                    "These lyrics are already in Latin script — nothing to romanize."
                )
            }
            persist(document, byLine)
            RomanizedLyrics(document.trackKey, byLine = byLine)
        } else {
            val plain = document.plainLyrics.takeIf { it.isNotBlank() }
                ?: throw RomanizationException("There is no lyric text to romanize.")
            val romanized = romanizer.romanize(plain)
                ?: throw RomanizationException(
                    "These lyrics are already in Latin script — nothing to romanize."
                )
            RomanizedLyrics(document.trackKey, plain = romanized)
        }
    }

    private suspend fun persist(document: LyricsDocument, byLine: Map<Int, String>) {
        val values = List(document.lines.size) { index -> byLine[index] }
        withContext(Dispatchers.IO) {
            lyricsDao.updateRomanization(document.trackKey, gson.toJson(values))
        }
    }

    private fun decode(json: String): List<String?>? = runCatching {
        val type = object : TypeToken<List<String?>>() {}.type
        gson.fromJson<List<String?>>(json, type)
    }.getOrNull()
}
