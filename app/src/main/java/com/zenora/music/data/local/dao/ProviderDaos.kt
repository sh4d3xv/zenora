package com.zenora.music.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.zenora.music.data.local.entity.CatalogCacheEntity
import com.zenora.music.data.local.entity.LyricsCacheEntity
import com.zenora.music.data.local.entity.PlaybackStateEntity

@Dao
interface LyricsDao {

    @Query("SELECT * FROM lyrics_cache WHERE trackKey = :trackKey LIMIT 1")
    suspend fun get(trackKey: String): LyricsCacheEntity?

    @Upsert
    suspend fun upsert(entity: LyricsCacheEntity)

    @Query("UPDATE lyrics_cache SET offsetMs = :offsetMs WHERE trackKey = :trackKey")
    suspend fun updateOffset(trackKey: String, offsetMs: Long)

    @Query("UPDATE lyrics_cache SET romanizationJson = :json WHERE trackKey = :trackKey")
    suspend fun updateRomanization(trackKey: String, json: String?)

    @Query("DELETE FROM lyrics_cache WHERE trackKey = :trackKey")
    suspend fun delete(trackKey: String)

    @Query("DELETE FROM lyrics_cache WHERE fetchedAt < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)

    @Query("SELECT COUNT(*) FROM lyrics_cache")
    suspend fun count(): Int
}

@Dao
interface CatalogCacheDao {

    @Query("SELECT * FROM catalog_cache WHERE key = :key AND expiresAt > :now LIMIT 1")
    suspend fun get(key: String, now: Long): CatalogCacheEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: CatalogCacheEntity)

    @Query("DELETE FROM catalog_cache WHERE expiresAt <= :now")
    suspend fun deleteExpired(now: Long)

    @Query("DELETE FROM catalog_cache")
    suspend fun clear()
}

@Dao
interface PlaybackStateDao {

    @Query("SELECT * FROM playback_state WHERE id = 1 LIMIT 1")
    suspend fun get(): PlaybackStateEntity?

    @Upsert
    suspend fun save(entity: PlaybackStateEntity)

    @Query("DELETE FROM playback_state")
    suspend fun clear()
}
