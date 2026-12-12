package com.oneasmr.app.domain.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioSkipTest {
    @Test
    fun `each press moves five seconds from the current position`() {
        val first = requireNotNull(AudioSkip.FORWARD.targetMs(12_345L, 60_000L))
        assertEquals(17_345L, first)
        assertEquals(22_345L, AudioSkip.FORWARD.targetMs(first, 60_000L))
        assertEquals(12_345L, AudioSkip.BACKWARD.targetMs(first, 60_000L))
    }

    @Test
    fun `skips stay in the current track even when it is shorter than five seconds`() {
        assertEquals(0L, AudioSkip.BACKWARD.targetMs(1_000L, 3_000L))
        assertEquals(3_000L, AudioSkip.FORWARD.targetMs(1_000L, 3_000L))
        assertEquals(0L, AudioSkip.BACKWARD.targetMs(0L, 60_000L))
        assertEquals(60_000L, AudioSkip.FORWARD.targetMs(60_000L, 60_000L))
    }

    @Test
    fun `unknown or empty duration never resets playback to zero`() {
        for (direction in AudioSkip.entries) {
            assertNull(direction.targetMs(12_345L, -1L))
            assertNull(direction.targetMs(12_345L, 0L))
        }
    }
}
