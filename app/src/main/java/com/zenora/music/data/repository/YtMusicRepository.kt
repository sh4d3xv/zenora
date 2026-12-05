package com.zenora.music.data.repository

import com.zenora.music.data.local.dao.PlaylistDao
import com.zenora.music.data.local.dao.TrackDao
import com.zenora.music.data.local.entity.PlaylistEntity
import com.zenora.music.data.local.entity.PlaylistTrackEntity
import com.zenora.music.data.local.entity.TrackEntity
import com.zenora.music.data.prefs.SettingsRepository
import com.zenora.music.data.remote.ytmusic.YtBrowsePage
import com.zenora.music.data.remote.ytmusic.YtContentFilter
import com.zenora.music.data.remote.ytmusic.YtItem
import com.zenora.music.data.remote.ytmusic.YtItemType
import com.zenora.music.data.remote.ytmusic.YtMusicClient
import com.zenora.music.data.remote.ytmusic.YtSearchPage
import com.zenora.music.domain.model.Track
import com.zenora.music.domain.model.TrackSource
import com.zenora.music.domain.provider.ProviderType
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Catalogue repository for the unofficial YouTube Music provider.
 *
 * Playback is resolved by the isolated YouTube provider: ZENORA asks
 * NewPipeExtractor for a short-lived audio URL and never persists it.
 */
@Singleton
class YtMusicRepository @Inject constructor(
    private val client: YtMusicClient,
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao,
    private val settingsRepository: SettingsRepository
) {

    suspend fun search(query: String): Result<YtSearchPage> = withContext(Dispatchers.IO) {
        runCatching {
            val settings = settingsRepository.settingsSnapshot()
            YtContentFilter.filter(client.search(query), settings)
        }
    }

    suspend fun charts(): Result<YtBrowsePage> = withContext(Dispatchers.IO) {
        runCatching {
            val settings = settingsRepository.settingsSnapshot()
            YtContentFilter.filter(client.charts(), settings)
        }
    }

    suspend fun home(): Result<YtBrowsePage> = withContext(Dispatchers.IO) {
        runCatching {
            val settings = settingsRepository.settingsSnapshot()
            YtContentFilter.filter(client.home(), settings)
        }
    }

    suspend fun moodsAndGenres(): Result<YtBrowsePage> = withContext(Dispatchers.IO) {
        runCatching {
            val settings = settingsRepository.settingsSnapshot()
            YtContentFilter.filter(client.moodsAndGenres(), settings)
        }
    }

    suspend fun browse(browseId: String): Result<YtBrowsePage> = withContext(Dispatchers.IO) {
        runCatching {
            val settings = settingsRepository.settingsSnapshot()
            YtContentFilter.filter(client.browse(browseId), settings)
        }
    }

    /** Saves a remote track into the local library so it can be favorited. */
    suspend fun saveTrack(item: YtItem): Result<Track> = withContext(Dispatchers.IO) {
        runCatching {
            val track = toTrack(item) ?: error("This item is not a playable track")
            trackDao.upsertAll(listOf(track.toEntity()))
            track
        }
    }

    /**
     * Imports a public YouTube Music playlist into the local library.
     * Re-importing refreshes the existing row instead of duplicating it.
     */
    suspend fun importPlaylist(item: YtItem): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val browseId = item.browseId ?: error("Playlist id is missing")
            val page = client.browse(browseId)
            val header = page.header
            val entries = page.tracks.filter { it.videoId != null }
            if (entries.isEmpty()) error("This playlist has no public tracks")

            val now = System.currentTimeMillis()
            val existing = playlistDao.getByRemoteId(browseId)
            val playlistId = if (existing != null) {
                playlistDao.updatePlaylist(
                    id = existing.id,
                    name = header?.title ?: item.title,
                    description = header?.subtitle?.ifBlank { null },
                    coverUri = header?.thumbnail ?: item.thumbnail,
                    updatedAt = now
                )
                playlistDao.clearTracks(existing.id)
                existing.id
            } else {
                playlistDao.insertPlaylist(
                    PlaylistEntity(
                        name = header?.title ?: item.title,
                        description = header?.subtitle?.ifBlank { null },
                        coverUri = header?.thumbnail ?: item.thumbnail,
                        createdAt = now,
                        updatedAt = now,
                        source = TrackSource.YOUTUBE.name,
                        remoteId = browseId,
                        isImported = true,
                        providerId = browseId,
                        providerType = ProviderType.YOUTUBE.name
                    )
                )
            }

            trackDao.upsertAll(entries.mapNotNull { toTrack(it)?.toEntity() })
            entries.forEachIndexed { index, entry ->
                val track = toTrack(entry) ?: return@forEachIndexed
                playlistDao.addTrack(
                    PlaylistTrackEntity(
                        playlistId = playlistId,
                        trackId = track.id,
                        position = index,
                        addedAt = now
                    )
                )
            }
            playlistId
        }
    }

    fun toTrack(item: YtItem): Track? {
        val videoId = item.videoId ?: return null
        return Track(
            id = "youtube:$videoId",
            title = item.title,
            artist = item.subtitle.substringBefore(" • ").ifBlank { "YouTube Music" },
            album = item.subtitle.split(" • ").getOrNull(1).orEmpty(),
            durationMs = item.durationMs,
            uri = null,
            artworkUri = item.thumbnail,
            source = TrackSource.YOUTUBE,
            externalUrl = "https://music.youtube.com/watch?v=$videoId",
            playable = true,
            dateAdded = System.currentTimeMillis(),
            trackNumber = 0,
            genre = null,
            providerId = videoId,
            providerType = ProviderType.YOUTUBE
        )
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
        genre = genre,
        providerId = providerId,
        providerType = providerType?.name
    )
}
