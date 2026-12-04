/*
 * ZENORA — GPL-3.0
 * Shared MediaItem mapping used by the phone UI connection and the
 * MediaLibraryService browse tree (Android Auto / Assistant).
 */
package com.zenora.music.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.zenora.music.domain.model.Track
import com.zenora.music.domain.provider.ProviderType

private const val KEY_PROVIDER_TYPE = "providerType"
private const val KEY_PROVIDER_ID = "providerId"
private const val KEY_SOURCE = "source"
private const val KEY_EXTERNAL_URL = "externalUrl"
private const val KEY_DURATION = "durationMs"

/**
 * Converts a library track into the same MediaItem shape the phone UI queues,
 * so playback state, provider hints and the YouTube resolver stay consistent
 * no matter which controller (phone, Android Auto, Assistant) started playback.
 */
fun Track.toPlaybackMediaItem(): MediaItem {
    val provider = resolvedProviderType
    val upstreamId = resolvedProviderId
    val mediaUri = when {
        provider == ProviderType.YOUTUBE && !upstreamId.isNullOrBlank() ->
            YouTubeDataSourceFactory.placeholder(upstreamId)
        else -> uri
    }
    val extras = Bundle().apply {
        putString(KEY_PROVIDER_TYPE, provider.name)
        putString(KEY_PROVIDER_ID, upstreamId)
        putString(KEY_SOURCE, source.name)
        putString(KEY_EXTERNAL_URL, externalUrl)
        putLong(KEY_DURATION, durationMs)
    }
    val metadataBuilder = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        .setIsBrowsable(false)
        .setIsPlayable(playable || mediaUri != null)
        .setExtras(extras)
    if (durationMs > 0L) metadataBuilder.setDurationMs(durationMs)
    artworkUri?.let { metadataBuilder.setArtworkUri(Uri.parse(it)) }
    return MediaItem.Builder()
        .setMediaId(id)
        .setUri(mediaUri)
        .setMediaMetadata(metadataBuilder.build())
        .build()
}

/** A folder node for the MediaLibraryService browse tree. */
fun browsableMediaItem(mediaId: String, title: String, subtitle: String? = null): MediaItem {
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
        .setIsBrowsable(true)
        .setIsPlayable(false)
        .apply { if (!subtitle.isNullOrBlank()) setSubtitle(subtitle) }
        .build()
    return MediaItem.Builder()
        .setMediaId(mediaId)
        .setMediaMetadata(metadata)
        .build()
}
