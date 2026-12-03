package io.github.nike442.despotifuck.engine

/**
 * Drops skip commands (next/previous) that arrive less than [minGapMs] after the last accepted skip,
 * so a burst of presses can't pile up inside the page. Play/pause always pass.
 */
class CommandThrottle(private val minGapMs: Long, private val now: () -> Long = System::currentTimeMillis) {
    private var lastSkipAt: Long? = null

    fun allow(command: String): Boolean {
        if (command != SpikePlayer.CMD_NEXT && command != SpikePlayer.CMD_PREV) return true
        val t = now()
        val last = lastSkipAt
        if (last != null && t - last < minGapMs) return false
        lastSkipAt = t
        return true
    }
}
