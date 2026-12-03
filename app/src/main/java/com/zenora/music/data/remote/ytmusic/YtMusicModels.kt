package com.zenora.music.data.remote.ytmusic

enum class YtItemType { SONG, VIDEO, ALBUM, ARTIST, PLAYLIST, EPISODE, UNKNOWN }

data class YtItem(
    val type: YtItemType,
    val title: String,
    val subtitle: String = "",
    val videoId: String? = null,
    val browseId: String? = null,
    val thumbnail: String? = null,
    val durationMs: Long = 0L,
    val year: String? = null,
    val explicit: Boolean = false
) {
    val stableId: String
        get() = videoId ?: browseId ?: "$type:$title"

    val externalUrl: String?
        get() = when {
            videoId != null -> "https://music.youtube.com/watch?v=$videoId"
            browseId != null && type == YtItemType.ARTIST ->
                "https://music.youtube.com/channel/$browseId"
            browseId != null && type == YtItemType.ALBUM ->
                "https://music.youtube.com/playlist?list=OLAK5uy_$browseId"
            browseId != null && type == YtItemType.PLAYLIST ->
                "https://music.youtube.com/playlist?list=${browseId.removePrefix("VL")}"
            else -> null
        }
}

data class YtSection(val title: String?, val items: List<YtItem>)

data class YtSearchPage(
    val topResult: YtItem? = null,
    val sections: List<YtSection> = emptyList()
) {
    val allItems: List<YtItem> get() = sections.flatMap { it.items }
}

data class YtHeader(
    val title: String,
    val subtitle: String = "",
    val description: String = "",
    val thumbnail: String? = null
)

data class YtBrowsePage(
    val header: YtHeader? = null,
    val tracks: List<YtItem> = emptyList(),
    val sections: List<YtSection> = emptyList()
)

data class YtLyricLine(
    val text: String,
    val startMs: Long,
    val endMs: Long
)

data class YtLyrics(
    val lines: List<YtLyricLine> = emptyList(),
    val plain: String? = null,
    val sourceLabel: String? = null
) {
    val hasTimestamps: Boolean get() = lines.isNotEmpty()
}

class YtMusicException(message: String, cause: Throwable? = null) : Exception(message, cause)
