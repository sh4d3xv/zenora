package com.zenora.music.data.remote.spotifypublic

enum class SpotifyEntityType { TRACK, ALBUM, PLAYLIST, ARTIST, EPISODE, SHOW, UNKNOWN }

data class SpotifyEmbedTrack(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val previewUrl: String?,
    val artworkUrl: String?
)

data class SpotifyEntity(
    val type: SpotifyEntityType,
    val id: String,
    val title: String,
    val subtitle: String,
    val description: String,
    val artworkUrl: String?,
    val durationMs: Long,
    val previewUrl: String?,
    val tracks: List<SpotifyEmbedTrack>,
    val externalUrl: String
)

class SpotifyPublicException(message: String, cause: Throwable? = null) : Exception(message, cause)
