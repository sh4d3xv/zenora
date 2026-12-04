package com.zenora.music.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackQueueTest {

    @Test
    fun `exact index is preserved`() {
        assertEquals(1, remapRestoredIndex(3, listOf(0, 3, 4)))
    }

    @Test
    fun `index before the queue maps to the first item`() {
        assertEquals(0, remapRestoredIndex(0, listOf(2, 5)))
    }

    @Test
    fun `removed current track falls back to the preceding playable item`() {
        // Stored queue: 0 playable, 1 removed, 2 current (removed), 3 playable.
        // The preceding playable row is stored index 0, so the filtered index is 0.
        assertEquals(0, remapRestoredIndex(2, listOf(0, 3)))
    }

    @Test
    fun `removed current track after every kept item falls back to the last item`() {
        assertEquals(1, remapRestoredIndex(9, listOf(0, 4)))
    }

    @Test
    fun `empty kept list is safe`() {
        assertEquals(0, remapRestoredIndex(4, emptyList()))
    }
}
