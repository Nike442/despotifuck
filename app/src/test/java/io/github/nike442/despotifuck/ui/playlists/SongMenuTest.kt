package io.github.nike442.despotifuck.ui.playlists

import io.github.nike442.despotifuck.spotify.TrackItem
import io.github.nike442.despotifuck.ui.playlists.MenuItem.AddToPlaylist
import io.github.nike442.despotifuck.ui.playlists.MenuItem.GoToAlbum
import io.github.nike442.despotifuck.ui.playlists.MenuItem.GoToArtist
import io.github.nike442.despotifuck.ui.playlists.MenuItem.RemoveFromLiked
import io.github.nike442.despotifuck.ui.playlists.MenuItem.RemoveFromPlaylist
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class SongMenuTest {
    private fun t(id: String, uid: String?) = TrackItem("spotify:track:$id", uid, "T", listOf("A"), "Al", null, 1_000, true)

    @Test
    fun menuItems_eachKind() {
        assertEquals(listOf(AddToPlaylist, RemoveFromPlaylist, GoToArtist, GoToAlbum), menuItems(ListKind.Playlist, editable = true))
        assertEquals(listOf(AddToPlaylist, GoToArtist, GoToAlbum), menuItems(ListKind.Playlist, editable = false))
        assertEquals(listOf(AddToPlaylist, RemoveFromLiked, GoToArtist, GoToAlbum), menuItems(ListKind.Liked, editable = false))
        assertEquals(listOf(AddToPlaylist, GoToArtist), menuItems(ListKind.Album, editable = false))
        for (kind in listOf(ListKind.Artist, ListKind.Search, ListKind.Suggestions)) {
            assertEquals(kind.name, listOf(AddToPlaylist, GoToArtist, GoToAlbum), menuItems(kind, editable = true))
        }
    }

    @Test
    fun removalFor_knowsTheNextRow() {
        assertEquals(
            PlaylistEdit.RemoveRow("spotify:playlist:e1", "spotify:track:a", beforeUid = "u2"),
            removalFor("spotify:playlist:e1", t("a", "u1"), next = t("b", "u2")),
        )
    }

    @Test
    fun removalFor_lastRow_hasNoNext() {
        assertEquals(
            PlaylistEdit.RemoveRow("spotify:playlist:e1", "spotify:track:a", beforeUid = null),
            removalFor("spotify:playlist:e1", t("a", "u1"), next = null),
        )
    }

    @Test
    fun removalFor_nextRowWithoutUid_putsItBackAtTheEnd() {
        // a row put back by Undo has no uid yet: Undo of the next removal can't aim before it
        assertEquals(null, (removalFor("spotify:playlist:e1", t("a", "u1"), next = t("b", null)) as PlaylistEdit.RemoveRow).beforeUid)
    }

    @Test
    fun isLocalSong_onlyForLocalFiles() {
        // 2026-12-13: a local file's menu offered Add and Remove, which always failed; it gets no menu now
        assertTrue(isLocalSong("spotify:local:Some+Artist:Some+Album:Some+Song:215"))
        assertFalse(isLocalSong("spotify:track:abc"))
    }
}
