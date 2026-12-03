package com.zenora.music.domain

sealed interface ScanState {
    data object Idle : ScanState
    data object Scanning : ScanState
    data class Done(val count: Int) : ScanState
    data class Failed(val message: String) : ScanState
}
