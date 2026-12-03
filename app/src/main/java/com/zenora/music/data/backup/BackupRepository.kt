package com.zenora.music.data.backup

import com.google.gson.Gson
import com.zenora.music.BuildConfig
import com.zenora.music.data.local.dao.FavoriteDao
import com.zenora.music.data.local.dao.HistoryDao
import com.zenora.music.data.local.dao.PlaylistDao
import com.zenora.music.data.local.dao.TrackDao
import com.zenora.music.data.prefs.AccentChoice
import com.zenora.music.data.prefs.SettingsRepository
import com.zenora.music.data.prefs.ThemeMode
import com.zenora.music.data.prefs.TranslationProvider
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * JSON backup and merge-restore for the local library.
 *
 * Restore never deletes: tracks are upserted, favorites added, history
 * appended, and playlists are matched by (name, source, providerId) so a
 * repeated restore reuses the existing playlist instead of duplicating it.
 * Unknown or newer formats are rejected before anything is written.
 */
@Singleton
class BackupRepository @Inject constructor(
    private val trackDao: TrackDao,
    private val favoriteDao: FavoriteDao,
    private val historyDao: HistoryDao,
    private val playlistDao: PlaylistDao,
    private val settingsRepository: SettingsRepository,
    private val gson: Gson
) {

    suspend fun exportJson(): String = withContext(Dispatchers.IO) {
        val settings = settingsRepository.settingsSnapshot()
        val backup = ZenoraBackup(
            exportedAt = System.currentTimeMillis(),
            appVersion = BuildConfig.VERSION_NAME,
            tracks = trackDao.allOnce(),
            favorites = favoriteDao.all(),
            history = historyDao.all(),
            playlists = playlistDao.allOnce(),
            playlistTracks = playlistDao.allMemberships(),
            settings = SettingsBackup(
                accent = settings.accent.name,
                pureBlack = settings.pureBlack,
                themeMode = settings.themeMode.name,
                dynamicIsland = settings.dynamicIslandEnabled,
                scanOnStart = settings.scanOnStart,
                playbackSpeed = settings.playbackSpeed,
                playbackPitch = settings.playbackPitch,
                skipSilence = settings.skipSilence,
                autoRadio = settings.autoRadio,
                translationProvider = settings.translationProvider.name,
                translationTargetLanguage = settings.translationTargetLanguage,
                translationModel = settings.translationModel
            )
        )
        gson.toJson(backup)
    }

    suspend fun restoreJson(raw: String): Result<RestoreReport> = runCatching {
        withContext(Dispatchers.IO) {
            val backup = runCatching { gson.fromJson(raw, ZenoraBackup::class.java) }
                .getOrNull()
                ?: throw BackupException("This file is not a ZENORA backup.")
            if (backup.format != ZenoraBackup.FORMAT) {
                throw BackupException("This file is not a ZENORA backup.")
            }
            if (backup.version !in 1..ZenoraBackup.CURRENT_VERSION) {
                throw BackupException(
                    "This backup was written by a newer ZENORA (version ${backup.version})."
                )
            }

            if (backup.tracks.isNotEmpty()) trackDao.upsertAll(backup.tracks)
            backup.favorites.forEach { favoriteDao.add(it) }
            if (backup.history.isNotEmpty()) {
                // Appending with fresh ids keeps existing history intact.
                historyDao.insertAll(backup.history.map { it.copy(id = 0L) })
            }

            val existing = playlistDao.allOnce().associateBy {
                PlaylistKey(it.name, it.source, it.providerId)
            }
            val idMap = mutableMapOf<Long, Long>()
            var created = 0
            var reused = 0
            backup.playlists.forEach { playlist ->
                val key = PlaylistKey(playlist.name, playlist.source, playlist.providerId)
                val match = existing[key]
                if (match != null) {
                    idMap[playlist.id] = match.id
                    reused++
                } else {
                    val newId = playlistDao.insertPlaylist(playlist.copy(id = 0L))
                    idMap[playlist.id] = newId
                    created++
                }
            }
            val memberships = backup.playlistTracks.mapNotNull { entry ->
                idMap[entry.playlistId]?.let { entry.copy(playlistId = it) }
            }
            if (memberships.isNotEmpty()) playlistDao.addTracks(memberships)

            backup.settings?.let { restoreSettings(it) }

            RestoreReport(
                tracks = backup.tracks.size,
                favorites = backup.favorites.size,
                history = backup.history.size,
                playlists = created,
                existingPlaylists = reused
            )
        }
    }

    private suspend fun restoreSettings(settings: SettingsBackup) {
        settings.accent?.let { value ->
            runCatching { AccentChoice.valueOf(value) }
                .onSuccess { settingsRepository.setAccent(it) }
        }
        settings.pureBlack?.let { settingsRepository.setPureBlack(it) }
        settings.themeMode?.let { value ->
            runCatching { ThemeMode.valueOf(value) }
                .onSuccess { settingsRepository.setThemeMode(it) }
        }
        settings.dynamicIsland?.let { settingsRepository.setDynamicIsland(it) }
        settings.scanOnStart?.let { settingsRepository.setScanOnStart(it) }
        settings.playbackSpeed?.let {
            settingsRepository.setPlaybackSpeed(it.coerceIn(0.5f, 2.0f))
        }
        settings.playbackPitch?.let {
            settingsRepository.setPlaybackPitch(it.coerceIn(0.5f, 2.0f))
        }
        settings.skipSilence?.let { settingsRepository.setSkipSilence(it) }
        settings.autoRadio?.let { settingsRepository.setAutoRadio(it) }
        settings.translationProvider?.let { value ->
            runCatching { TranslationProvider.valueOf(value) }
                .onSuccess { settingsRepository.setTranslationProvider(it) }
        }
        settings.translationTargetLanguage?.let {
            settingsRepository.setTranslationTargetLanguage(it)
        }
        settings.translationModel?.let { settingsRepository.setTranslationModel(it) }
    }

    private data class PlaylistKey(
        val name: String,
        val source: String,
        val providerId: String?
    )
}

class BackupException(message: String) : Exception(message)
