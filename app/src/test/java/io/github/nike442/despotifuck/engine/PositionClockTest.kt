package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class PositionClockTest {
    @Test
    fun playing_addsElapsed() {
        assertEquals(12_500L, PositionClock.estimate(10_000, 200_000, playing = true, elapsedMs = 2_500))
        assertEquals(10_000L, PositionClock.estimate(10_000, 200_000, playing = true, elapsedMs = -50))
    }

    @Test
    fun playing_capsAtDuration() {
        assertEquals(200_000L, PositionClock.estimate(199_000, 200_000, playing = true, elapsedMs = 5_000))
    }

    @Test
    fun paused_staysPut() {
        assertEquals(10_000L, PositionClock.estimate(10_000, 200_000, playing = false, elapsedMs = 5_000))
    }

    @Test
    fun unknownDuration_isNotCapped() {
        assertEquals(15_000L, PositionClock.estimate(10_000, 0, playing = true, elapsedMs = 5_000))
    }
}
