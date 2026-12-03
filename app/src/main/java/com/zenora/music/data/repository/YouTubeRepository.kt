package com.zenora.music.data.repository

import com.zenora.music.data.local.dao.TrackDao
import com.zenora.music.data.local.entity.TrackEntity
import com.zenora.music.domain.model.Track
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Backwards-compatible façade over the YouTube Music provider.
 *
 * The previous implementation required the user to paste a YouTube Data API
 * key. That requirement is gone: the public YouTube Music catalogue is used
 * instead, and official playback still happens in the YouTube Music app.
 */
@Singleton
class YouTubeRepository @Inject constructor(
    private val ytMusicRepository: YtMusicRepository,
    private val trackDao: TrackDao
) {

    suspend fun search(query: String): Result<List<Track>> =
        ytMusicRepository.search(query).map { page ->
            page.allItems.mapNotNull { ytMusicRepository.toTrack(it) }
                .distinctBy { it.id }
        }

    suspend fun trending(): Result<List<Track>> =
        ytMusicRepository.charts().map { page ->
            (page.tracks + page.sections.flatMap { it.items })
                .mapNotNull { ytMusicRepository.toTrack(it) }
                .distinctBy { it.id }
                .take(25)
        }

    suspend fun saveToLibrary(track: Track) = withContext(Dispatchers.IO) {
        trackDao.upsertAll(listOf(track.toEntity()))
    }

    private fun Track.toEntity(): TrackEntity = TrackEntity(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        uri = uri,
        artworkUri = artworkUri,
        source = source.name,
        externalUrl = externalUrl,
        playable = playable,
        dateAdded = dateAdded,
        trackNumber = trackNumber,
        genre = genre
    )
}
