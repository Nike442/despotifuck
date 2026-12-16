package io.github.nike442.despotifuck.engine

import android.media.session.PlaybackState

/** What the media card (notification, lock screen, Now Bar) does for the current state. */
enum class CardMode {
    /** No song yet: no card. */
    HIDDEN,

    /** Music plays: card shown and the service runs in the foreground, so Android keeps the player alive. */
    PLAYING,

    /**
     * Paused: card stays. The service leaves the foreground (and the card can be swiped away) once the pause has
     * lasted [ForegroundHold.HOLD_MS]; shorter pauses keep it, see [ForegroundHold].
     */
    PAUSED,
}

/** Playback state in the shape Android's media session wants it. [state] is PlaybackState.STATE_*. */
data class SessionPlayback(val state: Int, val positionMs: Long, val speed: Float, val actions: Long)

/** Pure mapping from the page's media state to the system media session (unit-tested; no Android calls). */
object SystemMediaState {
    /** The buttons every controller (watch, lock screen, Now Bar, earbuds) may press. */
    const val ACTIONS: Long = PlaybackState.ACTION_PLAY or
        PlaybackState.ACTION_PAUSE or
        PlaybackState.ACTION_PLAY_PAUSE or
        PlaybackState.ACTION_SKIP_TO_NEXT or
        PlaybackState.ACTION_SKIP_TO_PREVIOUS or
        PlaybackState.ACTION_STOP

    // Intent actions of the notification's own buttons (handled by PlaybackService.onStartCommand).
    const val BUTTON_PLAY = "io.github.nike442.despotifuck.PLAY"
    const val BUTTON_PAUSE = "io.github.nike442.despotifuck.PAUSE"
    const val BUTTON_NEXT = "io.github.nike442.despotifuck.NEXT"
    const val BUTTON_PREV = "io.github.nike442.despotifuck.PREV"

    fun playback(m: MediaState): SessionPlayback {
        val state = when {
            m.title.isEmpty() -> PlaybackState.STATE_NONE
            m.playing -> PlaybackState.STATE_PLAYING
            else -> PlaybackState.STATE_PAUSED
        }
        val duration = durationMs(m)
        val position = m.positionMs.coerceAtLeast(0).let { if (duration != null) it.coerceAtMost(duration) else it }
        return SessionPlayback(state, position, if (state == PlaybackState.STATE_PLAYING) 1f else 0f, ACTIONS)
    }

    /** null = unknown. */
    fun durationMs(m: MediaState): Long? = m.durationMs.takeIf { it > 0 }

    fun card(m: MediaState): CardMode = when {
        m.title.isEmpty() -> CardMode.HIDDEN
        m.playing -> CardMode.PLAYING
        else -> CardMode.PAUSED
    }

    fun commandFor(intentAction: String?): String? = when (intentAction) {
        BUTTON_PLAY -> PlayerCommand.PLAY
        BUTTON_PAUSE -> PlayerCommand.PAUSE
        BUTTON_NEXT -> PlayerCommand.NEXT
        BUTTON_PREV -> PlayerCommand.PREV
        else -> null
    }
}
