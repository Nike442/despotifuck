package io.github.nike442.despotifuck.engine

/**
 * Whether the music service stays in the foreground (Android's "keep me alive, I play music" status).
 *
 * It is kept while the music plays, and for [HOLD_MS] after it last played. Between songs the player reports
 * "paused" for about a second. Leaving the foreground then meant Android refused it back while the app was off screen
 * (Android 12+). A minute later Android stopped the service and cut the app's internet, so the music stopped (found
 * 2026-12-15). The hold also covers the volume rule's window ([VOLUME_RESUME_MS]), where the app plays again by
 * itself. Pure; [SystemMediaSession] owns it.
 */
class ForegroundHold {
    private var lastPlayingMs: Long? = null
    private var playingNow = false

    /** The card's mode now: true = be in the foreground. */
    fun keep(mode: CardMode, nowMs: Long): Boolean = when (mode) {
        CardMode.PLAYING -> {
            playingNow = true
            lastPlayingMs = nowMs
            true
        }
        CardMode.HIDDEN -> {
            playingNow = false
            lastPlayingMs = null
            false
        }
        CardMode.PAUSED -> {
            playingNow = false
            held(nowMs)
        }
    }

    /** While a pause is held: in how many ms the hold ends; else null. */
    fun releaseInMs(nowMs: Long): Long? {
        val last = lastPlayingMs ?: return null
        if (playingNow || !held(nowMs)) return null // playing, or already let go
        return last + HOLD_MS - nowMs
    }

    private fun held(nowMs: Long): Boolean {
        val last = lastPlayingMs ?: return false
        return nowMs - last < HOLD_MS
    }

    companion object {
        const val HOLD_MS = VOLUME_RESUME_MS
    }
}
