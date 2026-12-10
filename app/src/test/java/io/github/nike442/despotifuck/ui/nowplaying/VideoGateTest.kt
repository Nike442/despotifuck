package io.github.nike442.despotifuck.ui.nowplaying

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoGateTest {
    @Test
    fun plays_onlyOnScreenAndUncovered() {
        val g = VideoGate()
        assertTrue(g.plays)
        assertFalse(g.covered(true)) // the full lyrics cover it
        assertTrue(g.covered(false))
        assertFalse(g.started(false)) // the app went to the background
        assertTrue(g.started(true))
    }

    @Test
    fun uncovered_whileInTheBackground_staysPaused() {
        val g = VideoGate()
        g.covered(true)
        g.started(false)
        assertFalse(g.covered(false))
        assertTrue(g.started(true))
    }
}
