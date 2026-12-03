package com.zenora.music.data.lyrics

/** One sung word (or syllable group) inside a timed line. */
data class LyricWord(
    val text: String,
    val startMs: Long,
    val endMs: Long = 0L,
    val hasTrailingSpace: Boolean = true,
    val background: Boolean = false
) {
    val isTimed: Boolean get() = endMs > startMs
}

data class LyricLine(
    val text: String,
    val startMs: Long,
    val endMs: Long = 0L,
    /** Empty for line-synced sources; populated for enhanced LRC / TTML. */
    val words: List<LyricWord> = emptyList(),
    val translatedText: String? = null,
    val romanizedText: String? = null
) {
    val hasWordTiming: Boolean get() = words.isNotEmpty()
}

data class LyricsDocument(
    val trackKey: String,
    val provider: String,
    val lines: List<LyricLine>,
    val plainLyrics: String,
    val instrumental: Boolean,
    val sourceLabel: String?,
    val offsetMs: Long = 0L,
    /** `lrc`, `enhanced_lrc`, `ttml` or `plain`. */
    val format: String = "lrc",
    val language: String? = null,
    val translationLanguage: String? = null
) {
    val hasTimestamps: Boolean get() = lines.isNotEmpty()

    /** True when at least one line carries per-word timings. */
    val hasWordTiming: Boolean get() = lines.any { it.hasWordTiming }

    /** Index of the line playing at [positionMs], or -1 before the first line. */
    fun activeIndex(positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        val target = positionMs + offsetMs
        var low = 0
        var high = lines.lastIndex
        var result = -1
        while (low <= high) {
            val mid = (low + high) / 2
            if (lines[mid].startMs <= target) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    /** Index of the word playing inside [line] at [positionMs], or -1. */
    fun activeWordIndex(line: LyricLine, positionMs: Long): Int {
        if (line.words.isEmpty()) return -1
        val target = positionMs + offsetMs
        return line.words.indexOfLast { it.startMs <= target }
    }
}

sealed interface LyricsResult {
    data class Ready(val document: LyricsDocument) : LyricsResult
    data class Unavailable(
        val reason: String,
        val attempts: List<com.zenora.music.data.provider.ProviderAttempt> = emptyList()
    ) : LyricsResult
}
