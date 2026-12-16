package io.github.nike442.despotifuck.engine

/**
 * Turns a play/pause key (earbuds, keyboards) into play or pause.
 *
 * Android flips the state the app last reported, which lags behind quick presses: in the stress test (2026-12-15)
 * 21 presses 0.25 s apart from playing ended playing. Within [WINDOW_MS] of the last press this flips what that press
 * asked for instead; after it, the reported state counts again (a press the page ignored isn't remembered forever).
 * Pure; [SystemMediaSession] owns it.
 */
class PlayPauseToggle {
    private var lastAsked: String? = null
    private var lastPressMs = 0L

    fun press(nowMs: Long, reportedPlaying: Boolean): String {
        val asked = lastAsked
        val playing = if (asked != null && nowMs - lastPressMs < WINDOW_MS) asked == PlayerCommand.PLAY else reportedPlaying
        val command = if (playing) PlayerCommand.PAUSE else PlayerCommand.PLAY
        lastAsked = command
        lastPressMs = nowMs
        return command
    }

    companion object {
        const val WINDOW_MS = 1_500L
    }
}
