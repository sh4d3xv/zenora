package com.zenora.music.data.prefs

/**
 * Recent search terms used to be stored in a DataStore string *set*, which
 * silently loses their order, so the "recent searches" row could shuffle after
 * every restart. They are now encoded in one ordered string; [decode] still
 * accepts the old set so an installed app keeps its history.
 */
internal object SearchHistory {
    const val MAX_ENTRIES = 8
    private const val SEPARATOR = '\u001F'

    fun decode(encoded: String?, legacy: Set<String>?): List<String> {
        val ordered = encoded
            ?.split(SEPARATOR)
            ?.mapNotNull(::sanitize)
            ?.distinct()
            ?.take(MAX_ENTRIES)
            .orEmpty()
        if (ordered.isNotEmpty()) return ordered
        return legacy
            .orEmpty()
            .mapNotNull(::sanitize)
            .distinct()
            .take(MAX_ENTRIES)
    }

    /** Puts [term] first, removes an older copy regardless of case, caps the list. */
    fun add(current: List<String>, term: String): List<String> {
        val clean = sanitize(term) ?: return current
        return (listOf(clean) + current.filterNot { it.equals(clean, ignoreCase = true) })
            .take(MAX_ENTRIES)
    }

    fun encode(values: List<String>): String = values.joinToString(SEPARATOR.toString())

    private fun sanitize(term: String): String? = term
        .replace('\n', ' ')
        .replace('\r', ' ')
        .replace(SEPARATOR, ' ')
        .trim()
        .takeIf { it.length >= 2 }
}
