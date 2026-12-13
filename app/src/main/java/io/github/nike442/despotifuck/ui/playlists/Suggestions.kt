package io.github.nike442.despotifuck.ui.playlists

import io.github.nike442.despotifuck.spotify.TrackItem

/**
 * Spotify's suggested songs under one of Niko's playlists. [shown]: the ids shown so far (the newest
 * [SHOWN_MAX]), which Refresh skips so it brings new ones. [busy]: songs being added (⊕).
 */
data class Suggestions(
    val tracks: List<TrackItem>? = null,
    val shown: List<String> = emptyList(),
    val failed: Boolean = false,
    val busy: Set<String> = emptySet(),
    /** Every suggestion was added: new ones are asked for, and the section stays meanwhile. */
    val emptied: Boolean = false,
) {
    fun loaded(list: List<TrackItem>): Suggestions = copy(
        tracks = list,
        shown = (shown + list.map { it.uri.substringAfterLast(':') }).distinct().takeLast(SHOWN_MAX),
        failed = false,
        emptied = false,
    )

    fun loadFailed(): Suggestions = copy(failed = true)

    /** The ids Refresh asks Spotify to leave out. */
    val skipIds: List<String> get() = shown

    /** ⊕ tapped: null while that song is already being added. */
    fun adding(uri: String): Suggestions? = if (uri in busy) null else copy(busy = busy + uri)

    /** The song is in the playlist now: it leaves the suggestions. */
    fun added(uri: String): Suggestions {
        val left = tracks?.filter { it.uri != uri }
        return copy(tracks = left, busy = busy - uri, emptied = left != null && left.isEmpty())
    }

    fun addFailed(uri: String): Suggestions = copy(busy = busy - uri)

    /** Shown when there are songs to suggest, or to say they couldn't load (with Refresh). */
    val visible: Boolean get() = !tracks.isNullOrEmpty() || failed || emptied

    companion object {
        const val SHOWN_MAX = 200
    }
}
