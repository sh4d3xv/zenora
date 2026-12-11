/*
 * ZENORA — GPL-3.0
 * What the downloader needs from a track: one signed URL, its headers and the
 * container. Only providers with a stream resolver can be downloaded; Spotify
 * rows imported by URL stay metadata-only and local files are already offline.
 */
package com.zenora.music.data.download

import com.zenora.music.data.remote.ytmusic.StreamQualityPolicy
import com.zenora.music.data.remote.ytmusic.YouTubeStreamResolver
import com.zenora.music.domain.model.Track
import com.zenora.music.domain.provider.ProviderType
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DownloadSource(
    val url: String,
    val headers: Map<String, String>,
    val mimeType: String?,
    val quality: String?
)

interface DownloadSourceResolver {
    /** Returns null when this track has no downloadable stream. */
    suspend fun resolve(track: Track): DownloadSource?
}

@Singleton
class YouTubeDownloadSourceResolver @Inject constructor(
    private val streams: YouTubeStreamResolver,
    private val qualityPolicy: StreamQualityPolicy
) : DownloadSourceResolver {

    override suspend fun resolve(track: Track): DownloadSource? {
        if (track.resolvedProviderType != ProviderType.YOUTUBE) return null
        val videoId = track.resolvedProviderId.takeIf { it.isNotBlank() } ?: return null
        val resolved = withContext(Dispatchers.IO) {
            streams.resolveStream(videoId, qualityPolicy.ceilingBitrate())
        } ?: return null
        return DownloadSource(
            url = resolved.url,
            headers = resolved.headers,
            mimeType = resolved.mimeType,
            quality = if (resolved.bitrate > 0) "${resolved.bitrate / 1000} kbps" else null
        )
    }
}
