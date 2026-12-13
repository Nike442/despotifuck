package io.github.nike442.despotifuck.engine

import io.github.nike442.despotifuck.spotify.PlayerState

/** Picking the music up again after the player was rebuilt: the same song, from the same source, at the same spot. */
object Resume {
    /** Closer to the start than this, the song simply starts over. */
    const val FROM_START_BELOW_MS = 3_000L

    data class Plan(val contextUri: String, val trackUri: String, val positionMs: Long)

    /** From Spotify's player state (asked before the rebuild) and where the song was; null when there's nothing to resume. */
    fun plan(state: PlayerState?, positionMs: Long): Plan? {
        val track = state?.trackUri ?: return null
        val context = state.context?.uri ?: return null
        return Plan(context, track, if (positionMs < FROM_START_BELOW_MS) 0L else positionMs)
    }
}

/**
 * A spot asked for (the seek bar, a lyric line) while the page has nothing to move: a fresh page after a rebuild. The
 * next play starts the song there. Before (2026-12-13) a lyric tap right after the app rebuilt the player played from
 * the paused spot.
 */
class AskedSpot {
    private var asked: Long? = null

    fun ask(ms: Long) {
        asked = ms
    }

    /** Where the next resume starts: the asked spot (once), or else [lastMs]. */
    fun take(lastMs: Long): Long = (asked ?: lastMs).also { asked = null }

    /** The song played meanwhile: the spot was for the old page. */
    fun forget() {
        asked = null
    }
}
