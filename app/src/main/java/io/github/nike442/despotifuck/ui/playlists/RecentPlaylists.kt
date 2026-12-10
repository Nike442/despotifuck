package io.github.nike442.despotifuck.ui.playlists

import io.github.nike442.despotifuck.spotify.EditablePlaylist

/** The playlists Niko changed last come first in the Add to playlist sheet (kept on the phone only, uris only). */
object RecentPlaylists {
    const val MAX = 20

    /** [uri] was just used: it moves to the front. */
    fun used(recent: List<String>, uri: String): List<String> = (listOf(uri) + recent.filter { it != uri }).take(MAX)

    /** The recently used ones first, newest first, then the rest in Spotify's order. */
    fun order(all: List<EditablePlaylist>, recent: List<String>): List<EditablePlaylist> {
        val byUri = all.associateBy { it.uri }
        val first = recent.distinct().mapNotNull { byUri[it] }
        val firstUris = first.map { it.uri }.toSet()
        return first + all.filter { it.uri !in firstUris }
    }
}
