package io.github.nike442.despotifuck.engine

/**
 * Loads Spotify's page again after it failed to load. Example: the app started with no internet (airplane mode, a
 * dead zone), and nothing ever loaded the page again once the internet came back, so every call failed (found
 * 2026-12-15).
 *
 * The service reports each finished page load and each sign that the internet is there. A failed page then gets one
 * reload at a time, at most every [MIN_GAP_MS]. Pure; [PlaybackService] owns it.
 */
class PageRetry {
    private var failed = false
    private var lastReloadMs: Long? = null

    fun pageFinished(success: Boolean) {
        failed = !success
    }

    /** The internet is there (back, or newly checked by Android): true = load the page again now. */
    fun internetBack(nowMs: Long): Boolean {
        if (!failed) return false
        val last = lastReloadMs
        if (last != null && nowMs - last < MIN_GAP_MS) return false
        lastReloadMs = nowMs
        failed = false // a load is on its way; its own result says whether to try again
        return true
    }

    companion object {
        const val MIN_GAP_MS = 10_000L
    }
}
