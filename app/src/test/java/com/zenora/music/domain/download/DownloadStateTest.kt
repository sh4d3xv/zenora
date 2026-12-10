package com.zenora.music.domain.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadStateTest {

    @Test
    fun `queued can start or be cancelled only`() {
        assertTrue(DownloadTransitions.canTransition(DownloadState.QUEUED, DownloadState.RUNNING))
        assertTrue(DownloadTransitions.canTransition(DownloadState.QUEUED, DownloadState.CANCELLED))
        assertFalse(DownloadTransitions.canTransition(DownloadState.QUEUED, DownloadState.DONE))
        assertFalse(DownloadTransitions.canTransition(DownloadState.QUEUED, DownloadState.FAILED))
        assertFalse(DownloadTransitions.canTransition(DownloadState.QUEUED, DownloadState.QUEUED))
    }

    @Test
    fun `running can finish, fail or be cancelled`() {
        assertTrue(DownloadTransitions.canTransition(DownloadState.RUNNING, DownloadState.DONE))
        assertTrue(DownloadTransitions.canTransition(DownloadState.RUNNING, DownloadState.FAILED))
        assertTrue(DownloadTransitions.canTransition(DownloadState.RUNNING, DownloadState.CANCELLED))
        assertFalse(DownloadTransitions.canTransition(DownloadState.RUNNING, DownloadState.QUEUED))
    }

    @Test
    fun `terminal rows can only be queued again`() {
        listOf(DownloadState.DONE, DownloadState.FAILED, DownloadState.CANCELLED).forEach { from ->
            assertTrue(DownloadTransitions.canTransition(from, DownloadState.QUEUED))
            assertFalse(DownloadTransitions.canTransition(from, DownloadState.RUNNING))
            assertFalse(DownloadTransitions.canTransition(from, DownloadState.DONE))
        }
    }

    @Test
    fun `illegal transition keeps the current state`() {
        assertEquals(
            DownloadState.QUEUED,
            DownloadTransitions.next(DownloadState.QUEUED, DownloadState.DONE)
        )
        assertEquals(
            DownloadState.RUNNING,
            DownloadTransitions.next(DownloadState.QUEUED, DownloadState.RUNNING)
        )
    }

    @Test
    fun `active and terminal flags match the lifecycle`() {
        assertTrue(DownloadState.QUEUED.isActive)
        assertTrue(DownloadState.RUNNING.isActive)
        assertFalse(DownloadState.DONE.isActive)
        assertTrue(DownloadState.DONE.isTerminal)
        assertTrue(DownloadState.FAILED.isTerminal)
        assertTrue(DownloadState.CANCELLED.isTerminal)
        assertFalse(DownloadState.RUNNING.isTerminal)
    }
}
