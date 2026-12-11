package io.github.nike442.despotifuck.ui.home

import io.github.nike442.despotifuck.spotify.HomeTile
import io.github.nike442.despotifuck.spotify.PlaylistSummary
import io.github.nike442.despotifuck.ui.LoadState

/**
 * What Home shows: the saved copy at once, then Spotify's fresh answers. [tiles] null = not known yet, empty = none to
 * show. [note] is the quiet line shown when a refresh failed while the saved copy is on screen.
 */
data class HomeData(
    val tiles: List<HomeTile>?,
    val playlists: LoadState<List<PlaylistSummary>>,
    val note: String?,
    private val fromSaved: Boolean,
    private val freshTiles: Boolean = false,
    private val freshPlaylists: Boolean = false,
) {
    fun tilesLoaded(t: List<HomeTile>): HomeData = copy(tiles = t, freshTiles = true)

    fun tilesFailed(error: String): HomeData =
        if (fromSaved && tiles != null) copy(note = NOTE) else copy(tiles = tiles ?: emptyList())

    fun playlistsLoaded(p: List<PlaylistSummary>): HomeData = copy(playlists = LoadState.Loaded(p), freshPlaylists = true)

    fun playlistsFailed(error: String): HomeData =
        if (fromSaved && playlists is LoadState.Loaded) copy(note = NOTE) else copy(playlists = LoadState.Failed(error))

    fun retrying(): HomeData = copy(note = null, playlists = if (playlists is LoadState.Failed) LoadState.Loading else playlists)

    /** What to save: only a Home that came fresh from Spotify in full. */
    fun snapshot(): HomeSnapshot? {
        val p = playlists
        return if (freshTiles && freshPlaylists && tiles != null && p is LoadState.Loaded) HomeSnapshot(tiles, p.value) else null
    }

    companion object {
        const val NOTE = "Couldn't refresh. Showing your last Home."

        fun start(saved: HomeSnapshot?): HomeData =
            if (saved == null) HomeData(null, LoadState.Loading, null, fromSaved = false)
            else HomeData(saved.tiles, LoadState.Loaded(saved.playlists), null, fromSaved = true)
    }
}
