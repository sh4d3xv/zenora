package com.zenora.music.data.remote.ytmusic

import com.zenora.music.data.prefs.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YtContentFilterTest {

    private fun item(
        title: String = "Song",
        subtitle: String = "Artist",
        explicit: Boolean = false
    ) = YtItem(
        type = YtItemType.SONG,
        title = title,
        subtitle = subtitle,
        videoId = "vid",
        explicit = explicit
    )

    @Test
    fun defaultSettingsAllowEverything() {
        val settings = AppSettings()
        assertTrue(YtContentFilter.allows(item(explicit = true), settings))
        assertTrue(YtContentFilter.allows(item(title = "AI generated cover"), settings))
    }

    @Test
    fun blockExplicitDropsFlaggedItems() {
        val settings = AppSettings(blockExplicit = true)
        assertFalse(YtContentFilter.allows(item(explicit = true), settings))
        assertTrue(YtContentFilter.allows(item(explicit = false), settings))
    }

    @Test
    fun hideAiGeneratedMatchesCaseInsensitiveMarkers() {
        val settings = AppSettings(hideAiGenerated = true)
        assertFalse(YtContentFilter.allows(item(title = "AI Generated Dream"), settings))
        assertFalse(YtContentFilter.allows(item(title = "Song", subtitle = "Suno AI"), settings))
        assertTrue(YtContentFilter.allows(item(title = "Real Song", subtitle = "Band"), settings))
    }

    @Test
    fun familyFriendlyDropsExplicitAndAi() {
        val settings = AppSettings(familyFriendly = true)
        assertFalse(YtContentFilter.allows(item(explicit = true), settings))
        assertFalse(YtContentFilter.allows(item(title = "AI cover"), settings))
        assertFalse(
            YtContentFilter.allows(item(title = "Song", subtitle = "uncensored"), settings)
        )
        assertTrue(YtContentFilter.allows(item(title = "Song", subtitle = "Artist"), settings))
    }

    @Test
    fun browsePageFiltersTracksAndSections() {
        val page = YtBrowsePage(
            tracks = listOf(item(explicit = true), item(title = "Clean")),
            sections = listOf(
                YtSection("Shelf", listOf(item(title = "AI generated"), item(title = "Nice")))
            )
        )
        val filtered = YtContentFilter.filter(
            page,
            AppSettings(blockExplicit = true, hideAiGenerated = true)
        )
        assertEquals(1, filtered.tracks.size)
        assertEquals("Clean", filtered.tracks.first().title)
        assertEquals(1, filtered.sections.first().items.size)
        assertEquals("Nice", filtered.sections.first().items.first().title)
    }
}
