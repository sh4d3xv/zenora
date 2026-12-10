package com.zenora.music.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.zenora.music.data.local.dao.CatalogCacheDao
import com.zenora.music.data.local.dao.DownloadDao
import com.zenora.music.data.local.dao.FavoriteDao
import com.zenora.music.data.local.dao.HistoryDao
import com.zenora.music.data.local.dao.LyricsDao
import com.zenora.music.data.local.dao.PlaybackStateDao
import com.zenora.music.data.local.dao.PlaylistDao
import com.zenora.music.data.local.dao.TrackDao
import com.zenora.music.data.local.entity.CatalogCacheEntity
import com.zenora.music.data.local.entity.DownloadEntity
import com.zenora.music.data.local.entity.FavoriteEntity
import com.zenora.music.data.local.entity.HistoryEntity
import com.zenora.music.data.local.entity.LyricsCacheEntity
import com.zenora.music.data.local.entity.PlaybackStateEntity
import com.zenora.music.data.local.entity.PlaylistEntity
import com.zenora.music.data.local.entity.PlaylistTrackEntity
import com.zenora.music.data.local.entity.TrackEntity

@Database(
    entities = [
        TrackEntity::class,
        FavoriteEntity::class,
        HistoryEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        LyricsCacheEntity::class,
        CatalogCacheEntity::class,
        PlaybackStateEntity::class,
        DownloadEntity::class
    ],
    version = 4,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class ZenoraDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun historyDao(): HistoryDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun lyricsDao(): LyricsDao
    abstract fun catalogCacheDao(): CatalogCacheDao
    abstract fun playbackStateDao(): PlaybackStateDao
    abstract fun downloadDao(): DownloadDao

    companion object {
        /**
         * Additive 1 -> 2 migration. Existing tracks, favorites, history and
         * playlists are untouched; only the two provider cache tables appear.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `lyrics_cache` (
                        `trackKey` TEXT NOT NULL,
                        `provider` TEXT NOT NULL,
                        `syncedLyrics` TEXT,
                        `plainLyrics` TEXT,
                        `instrumental` INTEGER NOT NULL,
                        `sourceLabel` TEXT,
                        `offsetMs` INTEGER NOT NULL,
                        `fetchedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`trackKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_lyrics_cache_fetchedAt` " +
                        "ON `lyrics_cache` (`fetchedAt`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `catalog_cache` (
                        `key` TEXT NOT NULL,
                        `payload` TEXT NOT NULL,
                        `fetchedAt` INTEGER NOT NULL,
                        `expiresAt` INTEGER NOT NULL,
                        PRIMARY KEY(`key`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_catalog_cache_expiresAt` " +
                        "ON `catalog_cache` (`expiresAt`)"
                )
            }
        }

        /**
         * Additive 2 -> 3 migration.
         *
         *  - Tracks and playlists gain explicit provider columns. The primary
         *    keys do not change, so favorites, history and playlist rows stay
         *    valid.
         *  - Legacy prefixed ids are backfilled into providerId.
         *  - Lyrics cache gains structured word/translation/romanization
         *    fields; existing line-level rows are preserved.
         *  - A single-row playback_state table is created for session restore.
         *
         * No table is dropped or recreated, and destructive fallback is never
         * enabled.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tracks` ADD COLUMN `providerId` TEXT")
                db.execSQL("ALTER TABLE `tracks` ADD COLUMN `providerType` TEXT")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_tracks_providerType_providerId` " +
                        "ON `tracks` (`providerType`, `providerId`)"
                )

                db.execSQL("ALTER TABLE `playlists` ADD COLUMN `providerId` TEXT")
                db.execSQL("ALTER TABLE `playlists` ADD COLUMN `providerType` TEXT")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_playlists_providerType_providerId` " +
                        "ON `playlists` (`providerType`, `providerId`)"
                )

                db.execSQL("ALTER TABLE `lyrics_cache` ADD COLUMN `wordsJson` TEXT")
                db.execSQL("ALTER TABLE `lyrics_cache` ADD COLUMN `translationJson` TEXT")
                db.execSQL("ALTER TABLE `lyrics_cache` ADD COLUMN `romanizationJson` TEXT")
                db.execSQL("ALTER TABLE `lyrics_cache` ADD COLUMN `language` TEXT")
                db.execSQL("ALTER TABLE `lyrics_cache` ADD COLUMN `translationLanguage` TEXT")
                db.execSQL("ALTER TABLE `lyrics_cache` ADD COLUMN `translationProvider` TEXT")
                db.execSQL("ALTER TABLE `lyrics_cache` ADD COLUMN `translatedAt` INTEGER")
                db.execSQL("ALTER TABLE `lyrics_cache` ADD COLUMN `format` TEXT")
                db.execSQL(
                    "ALTER TABLE `lyrics_cache` ADD COLUMN `expiresAt` INTEGER NOT NULL DEFAULT 0"
                )

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `playback_state` (
                        `id` INTEGER NOT NULL,
                        `queueJson` TEXT NOT NULL,
                        `queueIndex` INTEGER NOT NULL,
                        `positionMs` INTEGER NOT NULL,
                        `shuffle` INTEGER NOT NULL,
                        `repeatMode` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )

                // Backfill provider identity from the legacy id prefixes.
                db.execSQL("UPDATE `tracks` SET `providerType` = `source` WHERE `providerType` IS NULL")
                db.execSQL(
                    "UPDATE `tracks` SET `providerId` = substr(`id`, 9) " +
                        "WHERE `source` = 'SPOTIFY' AND `id` LIKE 'spotify:%'"
                )
                db.execSQL(
                    "UPDATE `tracks` SET `providerId` = substr(`id`, 9) " +
                        "WHERE `source` = 'YOUTUBE' AND `id` LIKE 'youtube:%'"
                )
                db.execSQL(
                    "UPDATE `tracks` SET `providerId` = substr(`id`, 7) " +
                        "WHERE `source` = 'LOCAL' AND `id` LIKE 'local:%'"
                )

                db.execSQL("UPDATE `playlists` SET `providerType` = `source` WHERE `providerType` IS NULL")
                db.execSQL(
                    "UPDATE `playlists` SET `providerId` = substr(`remoteId`, 9) " +
                        "WHERE `source` = 'SPOTIFY' AND `remoteId` LIKE 'spotify:%'"
                )
                db.execSQL(
                    "UPDATE `playlists` SET `providerId` = `remoteId` " +
                        "WHERE `source` = 'YOUTUBE' AND `remoteId` IS NOT NULL"
                )
            }
        }

        /**
         * Additive 3 -> 4 migration: the offline cache table.
         *
         * Only `downloads` appears. Existing tracks, favorites, history,
         * playlists, lyrics cache and playback state are untouched, so a
         * device that never downloads anything keeps byte-identical data.
         * The foreign key cascades: removing a track also removes its cache
         * row. The cached file itself is deleted by the download service.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `downloads` (
                        `trackId` TEXT NOT NULL,
                        `state` TEXT NOT NULL,
                        `path` TEXT,
                        `bytes` INTEGER NOT NULL,
                        `totalBytes` INTEGER NOT NULL,
                        `quality` TEXT,
                        `error` TEXT,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`trackId`),
                        FOREIGN KEY(`trackId`) REFERENCES `tracks`(`id`)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_downloads_state` " +
                        "ON `downloads` (`state`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_downloads_updatedAt` " +
                        "ON `downloads` (`updatedAt`)"
                )
            }
        }
    }
}
