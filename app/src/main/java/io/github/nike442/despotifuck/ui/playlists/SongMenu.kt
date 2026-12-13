package io.github.nike442.despotifuck.ui.playlists

import io.github.nike442.despotifuck.spotify.TrackItem

/** The kind of list a song row sits in: it decides the long-press menu's items. */
enum class ListKind { Playlist, Liked, Album, Artist, Search, Suggestions }

enum class MenuItem { AddToPlaylist, RemoveFromPlaylist, RemoveFromLiked, GoToArtist, GoToAlbum }

/** A local file in a playlist (on the computer that added it): Spotify can't add, remove or look it up. */
fun isLocalSong(uri: String): Boolean = uri.startsWith("spotify:local:")

/** The long-press menu for a song in a [kind] list; [editable]: Niko can change that playlist. */
fun menuItems(kind: ListKind, editable: Boolean): List<MenuItem> = when (kind) {
    ListKind.Playlist -> if (editable) {
        listOf(MenuItem.AddToPlaylist, MenuItem.RemoveFromPlaylist, MenuItem.GoToArtist, MenuItem.GoToAlbum)
    } else {
        listOf(MenuItem.AddToPlaylist, MenuItem.GoToArtist, MenuItem.GoToAlbum)
    }
    ListKind.Liked -> listOf(MenuItem.AddToPlaylist, MenuItem.RemoveFromLiked, MenuItem.GoToArtist, MenuItem.GoToAlbum)
    ListKind.Album -> listOf(MenuItem.AddToPlaylist, MenuItem.GoToArtist)
    ListKind.Artist, ListKind.Search, ListKind.Suggestions -> listOf(MenuItem.AddToPlaylist, MenuItem.GoToArtist, MenuItem.GoToAlbum)
}

/**
 * "Remove from this playlist" on [track]'s row. Its Undo puts the song back before the row that came after it
 * ([next]), or at the end when that row has no uid yet (a row Undo put back) or there is none.
 */
fun removalFor(playlist: String, track: TrackItem, next: TrackItem?): PlaylistEdit.RemoveRow =
    PlaylistEdit.RemoveRow(playlist, track.uri, beforeUid = next?.uid)
