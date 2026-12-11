package io.github.nike442.despotifuck.ui.home

/** Spotify's tiles are asked for at most once per [minGapMs] (when Home is shown again), never on a timer. */
class TileRefresh(private val minGapMs: Long = 60_000) {
    private var last: Long? = null

    fun shouldAsk(nowMs: Long): Boolean {
        val l = last
        if (l != null && nowMs - l < minGapMs) return false
        last = nowMs
        return true
    }
}
