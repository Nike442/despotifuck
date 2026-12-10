package io.github.nike442.despotifuck.ui.nowplaying

import io.github.nike442.despotifuck.spotify.PlayerState

/** Which exact song id Now Playing uses. */
object SongPick {
    /**
     * The page's own signal first. Otherwise Spotify's player state, but only when the song it reports has the title
     * Gecko is playing: right after a song change Spotify can still report the previous song.
     */
    fun uri(signalUri: String?, fallback: PlayerState?, geckoTitle: String): String? {
        if (signalUri != null) return signalUri
        val p = fallback ?: return null
        val title = p.trackTitle ?: return null
        return p.trackUri?.takeIf { geckoTitle.isNotEmpty() && title == geckoTitle }
    }
}
