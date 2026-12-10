package io.github.nike442.despotifuck.engine

/**
 * Which song id to trust. The page names each new song in its own requests (the "track" message); Gecko reports the
 * song change itself a moment before or after. A name that arrived more than [STALE_MS] before Gecko's last song
 * change belongs to an older song (the page stopped naming songs), so it's not used.
 */
object SongId {
    const val STALE_MS = 3_000L

    fun resolve(signalUri: String?, signalAtMs: Long, songChangeAtMs: Long): String? =
        signalUri?.takeIf { signalAtMs >= songChangeAtMs - STALE_MS }
}
