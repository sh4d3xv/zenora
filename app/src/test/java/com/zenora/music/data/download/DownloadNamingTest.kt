package com.zenora.music.data.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadNamingTest {

    @Test
    fun `prefixed ids become plain file names`() {
        assertEquals("youtube_abc123.m4a", DownloadNaming.fileName("youtube:abc123", "audio/mp4"))
        assertEquals("spotify_4uLU6hMCjMI75M1A2tKUQC.webm", DownloadNaming.fileName(
            "spotify:4uLU6hMCjMI75M1A2tKUQC",
            "audio/webm"
        ))
    }

    @Test
    fun `path separators and traversal cannot escape the directory`() {
        val name = DownloadNaming.fileName("../../etc/passwd", "audio/mp4")

        assertFalse(name.contains('/'))
        assertFalse(name.contains(".."))
        assertEquals("etc_passwd.m4a", name)
    }

    @Test
    fun `mime parameters still select the container`() {
        assertEquals("webm", DownloadNaming.extensionFor("audio/webm; codecs=opus"))
        assertEquals("m4a", DownloadNaming.extensionFor(" audio/mp4 "))
        assertEquals("ogg", DownloadNaming.extensionFor("application/ogg"))
        assertEquals("mp3", DownloadNaming.extensionFor("audio/mpeg"))
    }

    @Test
    fun `unknown or missing mime falls back to bin`() {
        assertEquals("bin", DownloadNaming.extensionFor(null))
        assertEquals("bin", DownloadNaming.extensionFor("application/octet-stream"))
    }

    @Test
    fun `blank ids still get a usable name`() {
        assertEquals("track.bin", DownloadNaming.fileName(":::", null))
        assertEquals("track.m4a", DownloadNaming.fileName("", "audio/mp4"))
    }

    @Test
    fun `long ids are capped but stay unique enough`() {
        val name = DownloadNaming.baseName("youtube:" + "a".repeat(400))

        assertTrue(name.length <= 96)
        assertTrue(name.startsWith("youtube_"))
    }

    @Test
    fun `the part file keeps the final name as its prefix`() {
        assertEquals("youtube_abc.m4a.part", DownloadNaming.partName("youtube_abc.m4a"))
    }
}
