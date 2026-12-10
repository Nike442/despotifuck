package io.github.nike442.despotifuck

/** What the notification, the Now Bar and the status-bar chip ask MainActivity to show (an Intent extra). */
object OpenRequest {
    const val EXTRA = "dsf_open"
    const val NOW_PLAYING = "now-playing"

    fun wantsNowPlaying(extra: String?): Boolean = extra == NOW_PLAYING
}
