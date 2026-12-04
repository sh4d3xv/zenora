package com.zenora.music.data.backup

import com.google.gson.Gson
import com.zenora.music.data.local.entity.FavoriteEntity
import com.zenora.music.data.local.entity.PlaylistEntity
import com.zenora.music.data.local.entity.PlaylistTrackEntity
import com.zenora.music.data.local.entity.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupModelsTest {

    private val gson = Gson()

    @Test
    fun roundTripKeepsLibraryPlaylistsAndSettings() {
        val backup = ZenoraBackup(
            exportedAt = 123L,
            appVersion = "1.4.0",
            tracks = listOf(
                TrackEntity(
                    id = "local:1",
                    title = "Song",
                    artist = "Artist",
                    album = "Album",
                    durationMs = 200_000L,
                    uri = "content://music/1",
                    artworkUri = null,
                    source = "LOCAL",
                    externalUrl = null,
                    playable = true,
                    dateAdded = 10L,
                    trackNumber = 1,
                    genre = "Pop"
                )
            ),
            favorites = listOf(FavoriteEntity("local:1", 11L)),
            playlists = listOf(
                PlaylistEntity(
                    id = 7L,
                    name = "Mix",
                    description = null,
                    coverUri = null,
                    createdAt = 1L,
                    updatedAt = 2L,
                    source = "LOCAL",
                    remoteId = null,
                    isImported = false
                )
            ),
            playlistTracks = listOf(PlaylistTrackEntity(7L, "local:1", 0, 3L)),
            settings = SettingsBackup(
                accent = "CYAN",
                pureBlack = true,
                autoEqProfileName = "HD 600",
                autoEqProfileText = "Preamp: -6.0 dB\nFilter 1: ON PK Fc 100 Hz Gain 3.0 dB Q 1.0"
            )
        )

        val decoded = gson.fromJson(gson.toJson(backup), ZenoraBackup::class.java)

        assertEquals(ZenoraBackup.FORMAT, decoded.format)
        assertEquals(1, decoded.tracks.size)
        assertEquals("Song", decoded.tracks.first().title)
        assertEquals("local:1", decoded.favorites.first().trackId)
        assertEquals("Mix", decoded.playlists.first().name)
        assertEquals(1, decoded.playlistTracks.size)
        assertEquals("CYAN", decoded.settings?.accent)
        assertTrue(decoded.settings?.pureBlack == true)
        assertEquals("HD 600", decoded.settings?.autoEqProfileName)
        assertTrue(decoded.settings?.autoEqProfileText?.contains("Preamp") == true)
    }

    @Test
    fun restoreSummaryMentionsReusedPlaylists() {
        val report = RestoreReport(
            tracks = 3,
            favorites = 1,
            history = 2,
            playlists = 1,
            existingPlaylists = 2
        )
        assertTrue(report.summary.contains("3 tracks"))
        assertTrue(report.summary.contains("2 existing playlist"))
    }
}
