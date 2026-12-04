package com.zenora.music.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchHistoryTest {

    @Test
    fun `most recent term comes first`() {
        val history = SearchHistory.add(listOf("weeknd", "daft punk"), "blinding lights")
        assertEquals(listOf("blinding lights", "weeknd", "daft punk"), history)
    }

    @Test
    fun `repeating a term moves it to the front instead of duplicating it`() {
        val history = SearchHistory.add(listOf("weeknd", "daft punk"), "WEEKND")
        assertEquals(listOf("WEEKND", "daft punk"), history)
    }

    @Test
    fun `short or blank terms are ignored`() {
        val current = listOf("weeknd")
        assertEquals(current, SearchHistory.add(current, " "))
        assertEquals(current, SearchHistory.add(current, "a"))
    }

    @Test
    fun `history is capped`() {
        val full = (1..SearchHistory.MAX_ENTRIES).map { "term $it" }
        val updated = SearchHistory.add(full, "new term")
        assertEquals(SearchHistory.MAX_ENTRIES, updated.size)
        assertEquals("new term", updated.first())
        assertTrue("term ${SearchHistory.MAX_ENTRIES}" !in updated)
    }

    @Test
    fun `encoded order survives a round trip`() {
        val values = listOf("one two", "three four", "five six")
        assertEquals(values, SearchHistory.decode(SearchHistory.encode(values), null))
    }

    @Test
    fun `legacy set is still readable`() {
        val values = SearchHistory.decode(null, setOf("old search"))
        assertEquals(listOf("old search"), values)
    }

    @Test
    fun `encoded history wins over the legacy set`() {
        val values = SearchHistory.decode(
            SearchHistory.encode(listOf("newest", "older")),
            setOf("legacy")
        )
        assertEquals(listOf("newest", "older"), values)
    }

    @Test
    fun `separators and newlines cannot corrupt the encoding`() {
        val history = SearchHistory.add(emptyList(), "line\none\u001Ftwo")
        assertEquals(listOf("line one two"), history)
        assertEquals(history, SearchHistory.decode(SearchHistory.encode(history), null))
    }
}
