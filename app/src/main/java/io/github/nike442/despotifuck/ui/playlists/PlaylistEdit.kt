package io.github.nike442.despotifuck.ui.playlists

import io.github.nike442.despotifuck.spotify.CallResult
import io.github.nike442.despotifuck.spotify.SpotifyLibrary

/** One change to Niko's playlists (or Liked Songs), made by his tap; each has its Undo. */
sealed interface PlaylistEdit {
    val song: String

    /** The playlist it changes; null for Liked Songs. */
    val playlist: String?

    /** A tick or an untick in the Add to playlist sheet: the song in, or every copy out. */
    data class InPlaylist(override val playlist: String, override val song: String, val add: Boolean) : PlaylistEdit

    /**
     * "Remove from this playlist" on a row: the song out, by song as Spotify's own page does. [beforeUid] is the row
     * that came after it, so Undo can put it back in its spot (null: it was last).
     */
    data class RemoveRow(override val playlist: String, override val song: String, val beforeUid: String?) : PlaylistEdit

    /** The song added before the row [beforeUid], or at the end (⊕ on a suggestion; Undo of a removal). */
    data class AddAt(override val playlist: String, override val song: String, val beforeUid: String?) : PlaylistEdit

    /** Liked Songs (M3's ♡): "Remove from Liked Songs" in its list, and that removal's Undo. */
    data class Liked(override val song: String, val liked: Boolean) : PlaylistEdit {
        override val playlist: String? get() = null
    }
}

/** The change that takes this one back. */
fun PlaylistEdit.undo(): PlaylistEdit = when (this) {
    is PlaylistEdit.InPlaylist -> copy(add = !add)
    is PlaylistEdit.RemoveRow -> PlaylistEdit.AddAt(playlist, song, beforeUid)
    is PlaylistEdit.AddAt -> PlaylistEdit.InPlaylist(playlist, song, add = false)
    is PlaylistEdit.Liked -> copy(liked = !liked)
}

/** What the Undo message says once the change is made. */
fun PlaylistEdit.message(playlistName: String?): String {
    val name = playlistName ?: "playlist"
    return when (this) {
        is PlaylistEdit.InPlaylist -> if (add) "Added to $name" else "Removed from $name"
        is PlaylistEdit.RemoveRow -> "Removed from $name"
        is PlaylistEdit.AddAt -> "Added to $name"
        is PlaylistEdit.Liked -> if (liked) "Added to Liked Songs" else "Removed from Liked Songs"
    }
}

/** Sends the change to Spotify. */
suspend fun SpotifyLibrary.applyEdit(e: PlaylistEdit): CallResult<Unit> = when (e) {
    is PlaylistEdit.InPlaylist -> setInPlaylist(e.playlist, e.song, e.add)
    is PlaylistEdit.RemoveRow -> setInPlaylist(e.playlist, e.song, inIt = false)
    is PlaylistEdit.AddAt -> {
        val r = addToPlaylist(e.playlist, e.song, e.beforeUid)
        // putting a song back in its spot refused: at the end rather than lost (no answer may mean it went through)
        if (r is CallResult.Failed && r.error != "timeout" && e.beforeUid != null) addToPlaylist(e.playlist, e.song) else r
    }
    is PlaylistEdit.Liked -> setLiked(e.song, e.liked)
}
