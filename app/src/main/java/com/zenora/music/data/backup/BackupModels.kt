package com.zenora.music.data.backup

import com.zenora.music.data.local.entity.FavoriteEntity
import com.zenora.music.data.local.entity.HistoryEntity
import com.zenora.music.data.local.entity.PlaylistEntity
import com.zenora.music.data.local.entity.PlaylistTrackEntity
import com.zenora.music.data.local.entity.TrackEntity

/**
 * Portable snapshot of everything that is local to the device: library rows,
 * favorites, listening history, playlists and the user-facing settings.
 *
 * Lyrics caches, playback state and provider tokens are intentionally left
 * out — the first two rebuild themselves, and secrets must never leave the
 * device in a plain JSON file.
 */
data class ZenoraBackup(
    val format: String = FORMAT,
    val version: Int = CURRENT_VERSION,
    val exportedAt: Long = 0L,
    val appVersion: String = "",
    val tracks: List<TrackEntity> = emptyList(),
    val favorites: List<FavoriteEntity> = emptyList(),
    val history: List<HistoryEntity> = emptyList(),
    val playlists: List<PlaylistEntity> = emptyList(),
    val playlistTracks: List<PlaylistTrackEntity> = emptyList(),
    val settings: SettingsBackup? = null
) {
    companion object {
        const val FORMAT = "zenora-backup"
        const val CURRENT_VERSION = 1
    }
}

data class SettingsBackup(
    val accent: String? = null,
    val pureBlack: Boolean? = null,
    val themeMode: String? = null,
    val dynamicIsland: Boolean? = null,
    val scanOnStart: Boolean? = null,
    val playbackSpeed: Float? = null,
    val playbackPitch: Float? = null,
    val skipSilence: Boolean? = null,
    val autoRadio: Boolean? = null,
    val translationProvider: String? = null,
    val translationTargetLanguage: String? = null,
    val translationModel: String? = null,
    /** Imported AutoEQ profile; plain text, never a token. */
    val autoEqProfileName: String? = null,
    val autoEqProfileText: String? = null
)

data class RestoreReport(
    val tracks: Int,
    val favorites: Int,
    val history: Int,
    val playlists: Int,
    val existingPlaylists: Int
) {
    val summary: String
        get() = buildString {
            append("Restored ")
            append(tracks)
            append(" tracks, ")
            append(playlists)
            append(" playlists and ")
            append(history)
            append(" history rows.")
            if (existingPlaylists > 0) {
                append(" ")
                append(existingPlaylists)
                append(" existing playlist(s) were reused.")
            }
        }
}
