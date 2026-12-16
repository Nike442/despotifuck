package io.github.nike442.despotifuck.engine

/**
 * Loads Spotify's page again after it failed to load. Example: the app started with no internet (airplane mode, a
 * dead zone), and nothing ever loaded the page again once the internet came back, so every call failed (found
 * 2026-12-15).
 *
 * The service reports each finished page load and each sign that the internet is there or gone. A failed page is
 * loaded again when the internet comes back, or when a reload of ours failed too; one reload at a time, at most every
 * [MIN_GAP_MS]. Gecko also reports an interrupted load (a redirect while logging in) as a failure, and Android
 * re-checks a working internet often, so the internet merely still being there never reloads (review, 2026-12-15).
 * Pure; [PlaybackService] owns it.
 */
class PageRetry {
    private var failed = false
    private var online = false // not known yet counts as offline: the first sign may be the internet coming back
    private var reloading = false
    private var ourReloadFailed = false
    private var lastReloadMs: Long? = null

    fun pageFinished(success: Boolean) {
        failed = !success
        ourReloadFailed = reloading && !success
        reloading = false
    }

    fun internetLost() {
        online = false
    }

    /** The internet is there (back, or newly checked by Android): true = load the page again now. */
    fun internetBack(nowMs: Long): Boolean {
        val wasOffline = !online
        online = true
        if (!failed || !(wasOffline || ourReloadFailed)) return false
        val last = lastReloadMs
        if (last != null && nowMs - last < MIN_GAP_MS) return false
        lastReloadMs = nowMs
        failed = false // a load is on its way; its own result says whether to try again
        ourReloadFailed = false
        reloading = true
        return true
    }

    companion object {
        const val MIN_GAP_MS = 10_000L
    }
}
