package com.zenora.music.playback

/**
 * Restoring a saved queue removes rows that are no longer playable (for
 * example a moved local file). The saved queue index still points into the old
 * list, so it has to be mapped onto the filtered list instead of being reused
 * blindly.
 *
 * [keptStoredIndices] are the positions in the stored queue that survived, in
 * the same order as the filtered queue. The result is an index in that filtered
 * queue: the exact item when it survived, otherwise the closest playable item
 * before it, otherwise the first playable item.
 */
internal fun remapRestoredIndex(storedIndex: Int, keptStoredIndices: List<Int>): Int {
    if (keptStoredIndices.isEmpty()) return 0
    val exact = keptStoredIndices.indexOf(storedIndex)
    if (exact >= 0) return exact
    val before = keptStoredIndices.indexOfLast { it < storedIndex }
    return if (before >= 0) before else 0
}
