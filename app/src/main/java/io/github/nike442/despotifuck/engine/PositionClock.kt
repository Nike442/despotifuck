package io.github.nike442.despotifuck.engine

/** Where the song is now: Gecko reports a position now and then; while playing it moves on by the time since. */
object PositionClock {
    fun estimate(positionMs: Long, durationMs: Long, playing: Boolean, elapsedMs: Long): Long {
        val moved = if (playing) positionMs + elapsedMs.coerceAtLeast(0) else positionMs
        return if (durationMs > 0) moved.coerceAtMost(durationMs) else moved
    }
}
