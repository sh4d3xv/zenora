package com.zenora.music.data.download

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadFileStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun store(root: File = temp.newFolder("media")) = DownloadFileStore(root)

    @Test
    fun `promote renames the part and leaves no partial behind`() {
        val store = store()
        val fileName = "youtube_abc.m4a"
        store.openPart(fileName).use { it.write(ByteArray(64) { 1 }) }

        assertTrue(store.partFile(fileName).isFile)
        assertFalse(store.exists(fileName))

        assertTrue(store.promote(fileName))

        assertTrue(store.exists(fileName))
        assertFalse(store.partFile(fileName).exists())
        assertEquals(64L, store.finalFile(fileName).length())
    }

    @Test
    fun `promote refuses a missing or empty part`() {
        val store = store()

        assertFalse(store.promote("youtube_missing.m4a"))

        store.openPart("youtube_empty.m4a").close()
        assertFalse(store.promote("youtube_empty.m4a"))
        assertFalse(store.exists("youtube_empty.m4a"))
    }

    @Test
    fun `delete for track removes the final file and any part`() {
        val store = store()
        store.openPart("youtube_abc.m4a").use { it.write(ByteArray(8)) }
        store.promote("youtube_abc.m4a")
        store.openPart("youtube_abc.m4a").use { it.write(ByteArray(8)) }
        store.openPart("youtube_abc2.m4a").use { it.write(ByteArray(8)) }

        assertEquals(2, store.deleteForTrack("youtube:abc"))

        assertFalse(store.exists("youtube_abc.m4a"))
        assertFalse(store.partFile("youtube_abc.m4a").exists())
        assertTrue(store.partFile("youtube_abc2.m4a").exists())
    }

    @Test
    fun `delete partials ignores completed files and totals skip parts`() {
        val store = store()
        store.openPart("youtube_done.m4a").use { it.write(ByteArray(10)) }
        store.promote("youtube_done.m4a")
        store.openPart("youtube_stale.m4a").use { it.write(ByteArray(10)) }

        assertEquals(1, store.deletePartials())
        assertTrue(store.exists("youtube_done.m4a"))
        assertFalse(store.partFile("youtube_stale.m4a").exists())
        assertEquals(10L, store.totalBytes())
    }
}
