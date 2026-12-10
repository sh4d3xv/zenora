package com.zenora.music.data.local

import androidx.room.TypeConverter
import com.zenora.music.domain.download.DownloadState

/** Room converters for enums that are persisted by name. */
class Converters {

    @TypeConverter
    fun downloadStateToString(state: DownloadState): String = state.name

    @TypeConverter
    fun stringToDownloadState(value: String): DownloadState =
        DownloadState.entries.firstOrNull { it.name == value } ?: DownloadState.FAILED
}
