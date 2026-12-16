package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Stress test 2026-12-15: 21 play/pause presses 0.25 s apart from playing ended playing, not paused: Android flips the
 * state the app last reported, which lags behind quick presses, so several presses asked for the same thing.
 */
class PlayPauseToggleTest {
    private val window = PlayPauseToggle.WINDOW_MS

    @Test
    fun aPress_flipsWhatIsReported() {
        assertEquals(PlayerCommand.PAUSE, PlayPauseToggle().press(nowMs = 0, reportedPlaying = true))
        assertEquals(PlayerCommand.PLAY, PlayPauseToggle().press(nowMs = 0, reportedPlaying = false))
    }

    @Test
    fun quickPresses_flipWhatWasAskedLast() {
        val t = PlayPauseToggle()
        assertEquals(PlayerCommand.PAUSE, t.press(nowMs = 0, reportedPlaying = true))
        assertEquals(PlayerCommand.PLAY, t.press(nowMs = 250, reportedPlaying = true)) // the pause isn't reported yet
        assertEquals(PlayerCommand.PAUSE, t.press(nowMs = 500, reportedPlaying = true))
    }

    @Test
    fun aPressAfterTheWindow_goesByTheReportAgain() {
        val t = PlayPauseToggle()
        t.press(nowMs = 0, reportedPlaying = true)
        assertEquals(PlayerCommand.PAUSE, t.press(nowMs = window, reportedPlaying = true)) // the pause never took
    }
}
