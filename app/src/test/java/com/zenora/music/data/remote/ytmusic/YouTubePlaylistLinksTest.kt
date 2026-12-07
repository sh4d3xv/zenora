package com.zenora.music.data.remote.ytmusic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubePlaylistLinksTest {

    @Test
    fun readsListIdFromMusicPlaylistUrl() {
        val url = "https://music.youtube.com/playlist?list=PLabc123_-XYZ"
        assertEquals("PLabc123_-XYZ", YouTubePlaylistLinks.playlistId(url))
        assertEquals("VLPLabc123_-XYZ", YouTubePlaylistLinks.browseId(url))
    }

    @Test
    fun readsListIdFromWatchUrlWithExtraParameters() {
        val url = "https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=RDdQw4w9WgXcQ&index=2"
        assertEquals("RDdQw4w9WgXcQ", YouTubePlaylistLinks.playlistId(url))
    }

    @Test
    fun keepsAnExistingVlPrefix() {
        assertEquals("VLPLexisting", YouTubePlaylistLinks.browseId("youtube.com/playlist?list=VLPLexisting"))
    }

    @Test
    fun ignoresTextThatIsNotAYouTubeLink() {
        assertNull(YouTubePlaylistLinks.playlistId("https://example.com/playlist?list=PL123"))
        assertNull(YouTubePlaylistLinks.playlistId("just a search query"))
        assertNull(YouTubePlaylistLinks.browseId("https://open.spotify.com/playlist/abc"))
    }

    @Test
    fun ignoresYouTubeLinksWithoutAListParameter() {
        assertNull(YouTubePlaylistLinks.playlistId("https://youtu.be/dQw4w9WgXcQ"))
    }
}
