/*
 * ZENORA — GPL-3.0
 * The CSV/M3U interchange concept follows Metrolist's playlist importers
 * (GPL-3.0) and ZENORA's own PlaylistExport. See NOTICE.md.
 */
package com.zenora.music.data.playlistimport

import com.zenora.music.data.local.dao.TrackDao
import com.zenora.music.data.repository.PlaylistRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PlaylistImportReport(
    val playlistId: Long,
    val total: Int,
    val matched: Int,
    val unmatched: Int
) {
    val summary: String
        get() = "Imported $matched of $total tracks" +
            if (unmatched > 0) " ($unmatched not in your library)" else ""
}

class PlaylistImportException(message: String) : Exception(message)

/**
 * Import a playlist from a local file. Understood formats:
 *
 *  - M3U / M3U8 (`#EXTINF` + location), the format ZENORA exports;
 *  - CSV, semicolon-CSV and TSV with or without a header row;
 *  - JSON playlist dumps (Metrolist, RiMusic, InnerTune/OuterTune, YouTube
 *    Music, Spotify and most "export playlist" tools);
 *  - plain text lists: `Artist - Title`, `Title by Artist`, a YouTube URL or a
 *    bare 11-character video id.
 *
 * Rows are matched against the local library by video id, then location, then
 * title/artist. Unmatched rows are reported instead of being turned into fake
 * playable tracks.
 */
@Singleton
class PlaylistImportRepository @Inject constructor(
    private val trackDao: TrackDao,
    private val playlistRepository: PlaylistRepository
) {

    suspend fun import(name: String, content: String): Result<PlaylistImportReport> = runCatching {
        withContext(Dispatchers.IO) {
            val rows = PlaylistFileParser.parse(content)
            if (rows.isEmpty()) {
                throw PlaylistImportException("No tracks were found in this file.")
            }
            val playlistId = playlistRepository.create(
                name = name.ifBlank { "Imported playlist" },
                description = "Imported from a local file"
            )
            var matched = 0
            var unmatched = 0
            rows.forEach { row ->
                val track = match(row)
                if (track != null) {
                    playlistRepository.addTrack(playlistId, track.id)
                    matched++
                } else {
                    unmatched++
                }
            }
            if (matched == 0) {
                playlistRepository.delete(playlistId)
                throw PlaylistImportException(
                    "None of the ${rows.size} tracks are in your library yet. Scan your files and try again."
                )
            }
            PlaylistImportReport(
                playlistId = playlistId,
                total = rows.size,
                matched = matched,
                unmatched = unmatched
            )
        }
    }

    private suspend fun match(row: ImportedRow): com.zenora.music.data.local.entity.TrackEntity? {
        row.videoId?.takeIf { it.isNotBlank() }?.let { videoId ->
            trackDao.findByVideoId(videoId)?.let { return it }
        }
        row.location?.takeIf { it.isNotBlank() }?.let { location ->
            trackDao.findByLocation(location)?.let { return it }
        }
        val title = row.title.trim()
        if (title.isBlank()) return null
        val artist = row.artist.trim()
        return if (artist.isNotBlank()) {
            trackDao.findMatch(title, artist) ?: trackDao.findByTitle(title)
        } else {
            trackDao.findByTitle(title)
        }
    }
}
