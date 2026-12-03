package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandThrottleTest {
    private var clock = 0L
    private val throttle = CommandThrottle(minGapMs = 500) { clock }

    @Test
    fun firstSkipIsAllowed() {
        assertTrue(throttle.allow(SpikePlayer.CMD_NEXT))
    }

    @Test
    fun rapidSecondSkipIsDropped() {
        throttle.allow(SpikePlayer.CMD_NEXT)
        clock = 200
        assertFalse(throttle.allow(SpikePlayer.CMD_NEXT))
    }

    @Test
    fun skipAfterTheGapIsAllowed() {
        throttle.allow(SpikePlayer.CMD_NEXT)
        clock = 200
        throttle.allow(SpikePlayer.CMD_NEXT) // dropped, does not restart the window
        clock = 500
        assertTrue(throttle.allow(SpikePlayer.CMD_NEXT))
    }

    @Test
    fun nextAndPreviousShareTheWindow() {
        throttle.allow(SpikePlayer.CMD_NEXT)
        clock = 100
        assertFalse(throttle.allow(SpikePlayer.CMD_PREV))
    }

    @Test
    fun playAndPauseAreNeverThrottled() {
        throttle.allow(SpikePlayer.CMD_NEXT)
        assertTrue(throttle.allow(SpikePlayer.CMD_PAUSE))
        assertTrue(throttle.allow(SpikePlayer.CMD_PLAY))
        assertTrue(throttle.allow(SpikePlayer.CMD_PAUSE))
    }
}
