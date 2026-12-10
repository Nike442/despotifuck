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
