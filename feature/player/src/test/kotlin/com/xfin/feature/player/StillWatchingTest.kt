package com.xfin.feature.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StillWatchingTest {
    private val threeHours = 3 * 60 * 60_000L

    @Test
    fun offNeverAsks() {
        assertNull(remainingMs(idleMs = threeHours * 10, timeoutMs = 0))
    }

    @Test
    fun waitsOutTheRestOfTheTimeout() {
        assertEquals(threeHours, remainingMs(idleMs = 0, timeoutMs = threeHours))
        assertEquals(60_000L, remainingMs(idleMs = threeHours - 60_000, timeoutMs = threeHours))
    }

    @Test
    fun asksOnceTheTimeoutHasPassed() {
        assertEquals(0L, remainingMs(idleMs = threeHours, timeoutMs = threeHours))
        assertEquals(0L, remainingMs(idleMs = threeHours + 5_000, timeoutMs = threeHours))
    }
}
