package com.zenora.music.playback

import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import com.zenora.music.data.remote.ytmusic.YouTubeStreamResolver
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Media3 data source that resolves `zenora-yt://<videoId>` placeholder URIs to
 * a short-lived YouTube audio URL right before ExoPlayer opens them.
 *
 * Keeping the placeholder in the MediaItem means the queue survives a restart
 * without storing expiring signatures; the URL is fetched again on demand.
 */
@Singleton
class YouTubeDataSourceFactory @Inject constructor(
    private val resolver: YouTubeStreamResolver
) {

    fun create(): DataSource.Factory {
        val upstream = DefaultHttpDataSource.Factory()
            .setUserAgent(USER_AGENT)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
            .setAllowCrossProtocolRedirects(true)

        return ResolvingDataSource.Factory(upstream) { spec: DataSpec ->
            if (spec.uri.scheme != SCHEME) {
                spec
            } else {
                val videoId = spec.uri.host ?: spec.uri.schemeSpecificPart
                val resolved = resolver.resolve(videoId)
                    ?: throw IOException("This YouTube track cannot be streamed right now.")
                spec.withUri(Uri.parse(resolved))
            }
        }
    }

    companion object {
        const val SCHEME = "zenora-yt"
        private const val USER_AGENT = "ZENORA/1.3 (Android)"

        fun placeholder(videoId: String): String = "$SCHEME://$videoId"
    }
}
