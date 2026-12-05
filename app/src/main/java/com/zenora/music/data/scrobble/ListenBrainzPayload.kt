package com.zenora.music.data.scrobble

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.zenora.music.domain.model.Track

/**
 * Builds the JSON ListenBrainz expects for "playing now" and completed listens.
 *
 * Kept pure so the payload shape can be unit-tested without a network or a
 * token. ListenBrainz rejects a `listened_at` that is missing for a single
 * listen and rejects `listened_at` for a playing-now update, so the two paths
 * are deliberately separate.
 */
object ListenBrainzPayload {

    fun trackMetadata(track: Track): JsonObject = JsonObject().apply {
        addProperty("artist_name", track.artist.ifBlank { "Unknown artist" })
        addProperty("track_name", track.title)
        track.album.takeIf { it.isNotBlank() }?.let { addProperty("release_name", it) }
        add("additional_info", JsonObject().apply {
            addProperty("media_player", "ZENORA")
            addProperty("submission_client", "ZENORA")
            if (track.durationMs > 0L) addProperty("duration_ms", track.durationMs)
        })
    }

    fun nowPlaying(track: Track): JsonObject = JsonObject().apply {
        addProperty("listen_type", "playing_now")
        add("payload", JsonArray().apply {
            add(JsonObject().apply { add("track_metadata", trackMetadata(track)) })
        })
    }

    fun single(track: Track, listenedAtSeconds: Long): JsonObject = JsonObject().apply {
        addProperty("listen_type", "single")
        add("payload", JsonArray().apply {
            add(JsonObject().apply {
                addProperty("listened_at", listenedAtSeconds.coerceAtLeast(1L))
                add("track_metadata", trackMetadata(track))
            })
        })
    }
}
