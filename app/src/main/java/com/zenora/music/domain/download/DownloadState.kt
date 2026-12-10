package com.zenora.music.domain.download

/**
 * Lifecycle of one offline download.
 *
 * The database stores the enum name, so adding a state later is additive. The
 * transition table here is the single source of truth for what the download
 * service may do; it is pure Kotlin and unit tested without Android.
 */
enum class DownloadState {
    QUEUED,
    RUNNING,
    DONE,
    FAILED,
    CANCELLED;

    val isActive: Boolean
        get() = this == QUEUED || this == RUNNING

    val isTerminal: Boolean
        get() = this == DONE || this == FAILED || this == CANCELLED
}

object DownloadTransitions {

    private val allowed: Map<DownloadState, Set<DownloadState>> = mapOf(
        DownloadState.QUEUED to setOf(
            DownloadState.RUNNING,
            DownloadState.CANCELLED
        ),
        DownloadState.RUNNING to setOf(
            DownloadState.DONE,
            DownloadState.FAILED,
            DownloadState.CANCELLED
        ),
        DownloadState.DONE to setOf(
            // Re-downloading a track that was already cached.
            DownloadState.QUEUED
        ),
        DownloadState.FAILED to setOf(
            DownloadState.QUEUED,
            DownloadState.CANCELLED
        ),
        DownloadState.CANCELLED to setOf(
            DownloadState.QUEUED
        )
    )

    fun canTransition(from: DownloadState, to: DownloadState): Boolean =
        allowed[from]?.contains(to) == true

    /** Returns [to] when legal, otherwise keeps [from]. */
    fun next(from: DownloadState, to: DownloadState): DownloadState =
        if (canTransition(from, to)) to else from
}
