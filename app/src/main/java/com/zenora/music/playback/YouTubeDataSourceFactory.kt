/*
 * ZENORA — GPL-3.0
 * Media3 data source that resolves `zenora-yt://<videoId>` placeholder URIs to
 * a short-lived YouTube audio URL right before ExoPlayer opens them.
 */
package com.zenora.music.playback

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import com.zenora.music.data.remote.ytmusic.StreamQualityPolicy
import com.zenora.music.data.remote.ytmusic.YouTubeStreamResolver
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Resolves the queue's placeholder URI and applies the exact request headers
 * its media URL expects. googlevideo signs the client identity into the URL,
 * so a fetch with the wrong User-Agent is throttled or refused with 403.
 *
 * The resolved source is wrapped in [ChunkedDataSource]: googlevideo paces an
 * open-ended read down to about playback speed but serves bounded ranges at
 * line rate, and Media3 always opens a progressive source open-ended.
 *
 * Keeping the placeholder in the MediaItem means the queue survives a restart
 * without storing expiring signatures; the URL is fetched again on demand.
 */
@UnstableApi
@Singleton
class YouTubeDataSourceFactory @Inject constructor(
    private val resolver: YouTubeStreamResolver,
    private val qualityPolicy: StreamQualityPolicy
) {

    fun create(): DataSource.Factory {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
            .setAllowCrossProtocolRedirects(true)

        val ranged = ChunkedDataSource.Factory(httpFactory)

        return ResolvingDataSource.Factory(ranged) { spec: DataSpec ->
            if (spec.uri.scheme != SCHEME) {
                spec
            } else {
                val videoId = spec.uri.host ?: spec.uri.schemeSpecificPart
                val resolved = resolver.resolveStream(
                    videoId,
                    maxBitrate = qualityPolicy.ceilingBitrate()
                ) ?: throw IOException("This YouTube track cannot be streamed right now.")
                spec
                    .withUri(Uri.parse(resolved.url))
                    .withRequestHeaders(resolved.headers)
            }
        }
    }

    companion object {
        const val SCHEME = "zenora-yt"

        fun placeholder(videoId: String): String = "$SCHEME://$videoId"
    }
}
