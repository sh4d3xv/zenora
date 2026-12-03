package com.zenora.music.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Cached lyrics document for one track. One row per track key so the manual
 * sync offset survives app restarts without a second table.
 *
 * v3 adds the structured fields needed for word-level lyrics, translation and
 * romanization while keeping the original line-level columns intact, so old
 * rows keep working after the additive migration.
 */
@Entity(tableName = "lyrics_cache", indices = [Index("fetchedAt")])
data class LyricsCacheEntity(
    @PrimaryKey val trackKey: String,
    val provider: String,
    val syncedLyrics: String?,
    val plainLyrics: String?,
    val instrumental: Boolean,
    val sourceLabel: String?,
    val offsetMs: Long,
    val fetchedAt: Long,
    /** JSON array of per-line word timings. Null when the source is line-only. */
    val wordsJson: String? = null,
    /** JSON array of translated lines, aligned with [syncedLyrics]. */
    val translationJson: String? = null,
    /** JSON array of romanized lines, aligned with [syncedLyrics]. */
    val romanizationJson: String? = null,
    val language: String? = null,
    val translationLanguage: String? = null,
    val translationProvider: String? = null,
    val translatedAt: Long? = null,
    /** `lrc`, `enhanced_lrc`, `ttml` or `plain`. */
    val format: String? = null,
    /** 0 means the entry never expires. */
    @ColumnInfo(defaultValue = "0")
    val expiresAt: Long = 0L
)

/**
 * Raw JSON cache for public catalogue responses (YouTube Music, Spotify embed).
 * Keeps repeat navigation instant and reduces upstream traffic.
 */
@Entity(tableName = "catalog_cache", indices = [Index("expiresAt")])
data class CatalogCacheEntity(
    @PrimaryKey val key: String,
    val payload: String,
    val fetchedAt: Long,
    val expiresAt: Long
)

/**
 * Last playback session. Single row (`id = 1`) so restoring is a cheap read.
 * Only local, playable tracks are stored; provider metadata would not make a
 * remote metadata-only row playable.
 */
@Entity(tableName = "playback_state")
data class PlaybackStateEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val queueJson: String,
    val queueIndex: Int,
    val positionMs: Long,
    val shuffle: Boolean,
    val repeatMode: Int,
    val updatedAt: Long
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
