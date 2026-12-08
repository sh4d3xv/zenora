package com.zenora.music.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FailureSkipPolicyTest {

    @Test
    fun `skips up to the consecutive budget then stops`() {
        val policy = FailureSkipPolicy(maxConsecutive = 3)
        assertTrue(policy.onError(positionMs = 0))
        assertTrue(policy.onError(positionMs = 0))
        assertTrue(policy.onError(positionMs = 0))
        assertFalse(policy.onError(positionMs = 0))
        assertEquals(4, policy.consecutiveFailures)
    }

    @Test
    fun `healthy progress re-arms the budget`() {
        val policy = FailureSkipPolicy(maxConsecutive = 3, healthyProgressMs = 30_000)
        repeat(3) { assertTrue(policy.onError(positionMs = 0)) }
        // The fourth track played for a minute before failing, so it counts as
        // a fresh start instead of the next skip being refused.
        assertTrue(policy.onError(positionMs = 60_000))
        assertEquals(1, policy.consecutiveFailures)
    }

    @Test
    fun `progress just under the threshold does not re-arm`() {
        val policy = FailureSkipPolicy(maxConsecutive = 1, healthyProgressMs = 30_000)
        assertTrue(policy.onError(positionMs = 0))
        assertFalse(policy.onError(positionMs = 29_999))
    }

    @Test
    fun `reset starts a new budget`() {
        val policy = FailureSkipPolicy(maxConsecutive = 1)
        assertFalse(policy.onError(positionMs = 0).let { policy.onError(positionMs = 0) })
        policy.reset()
        assertTrue(policy.onError(positionMs = 0))
        assertEquals(1, policy.consecutiveFailures)
    }
}
