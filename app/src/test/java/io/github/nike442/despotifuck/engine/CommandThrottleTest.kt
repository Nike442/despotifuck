package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandThrottleTest {
    private var clock = 0L
    private val throttle = CommandThrottle(minGapMs = 500) { clock }

    @Test
    fun firstSkipIsAllowed() {
        assertTrue(throttle.allow(PlayerCommand.NEXT))
    }

    @Test
    fun rapidSecondSkipIsDropped() {
        throttle.allow(PlayerCommand.NEXT)
        clock = 200
        assertFalse(throttle.allow(PlayerCommand.NEXT))
    }

    @Test
    fun skipAfterTheGapIsAllowed() {
        throttle.allow(PlayerCommand.NEXT)
        clock = 200
        throttle.allow(PlayerCommand.NEXT) // dropped, does not restart the window
        clock = 500
        assertTrue(throttle.allow(PlayerCommand.NEXT))
    }

    @Test
    fun nextAndPreviousShareTheWindow() {
        throttle.allow(PlayerCommand.NEXT)
        clock = 100
        assertFalse(throttle.allow(PlayerCommand.PREV))
    }

    @Test
    fun playAndPauseAreNeverThrottled() {
        throttle.allow(PlayerCommand.NEXT)
        assertTrue(throttle.allow(PlayerCommand.PAUSE))
        assertTrue(throttle.allow(PlayerCommand.PLAY))
        assertTrue(throttle.allow(PlayerCommand.PAUSE))
    }
}
