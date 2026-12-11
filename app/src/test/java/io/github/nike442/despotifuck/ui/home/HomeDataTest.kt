package io.github.nike442.despotifuck.ui.home

import io.github.nike442.despotifuck.spotify.HomeTile
import io.github.nike442.despotifuck.spotify.PlaylistSummary
import io.github.nike442.despotifuck.spotify.TileKind
import io.github.nike442.despotifuck.ui.LoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val tile1 = HomeTile(TileKind.Playlist, "spotify:playlist:p1", "Gym", "https://i/p1")
private val tile2 = HomeTile(TileKind.Liked, "spotify:user:u:collection", "Liked Songs", null)
private val pl1 = PlaylistSummary("spotify:playlist:p1", "Gym", "Niko", "https://i/p1")
private val pl2 = PlaylistSummary("spotify:playlist:p2", "Chill", "Niko", null)
private val saved = HomeSnapshot(listOf(tile1), listOf(pl1))

class HomeDataTest {
    @Test
    fun start_withSaved_showsItAtOnce() {
        val d = HomeData.start(saved)
        assertEquals(listOf(tile1), d.tiles)
        assertEquals(LoadState.Loaded(listOf(pl1)), d.playlists)
        assertNull(d.note)
    }

    @Test
    fun start_withoutSaved_isLoading() {
        val d = HomeData.start(null)
        assertNull(d.tiles)
        assertEquals(LoadState.Loading, d.playlists)
        assertNull(d.note)
    }

    @Test
    fun fresh_replacesSaved() {
        val d = HomeData.start(saved).tilesLoaded(listOf(tile2)).playlistsLoaded(listOf(pl2))
        assertEquals(listOf(tile2), d.tiles)
        assertEquals(LoadState.Loaded(listOf(pl2)), d.playlists)
        assertNull(d.note)
    }

    @Test
    fun playlistsFailed_withSaved_keepsThemWithANote() {
        val d = HomeData.start(saved).playlistsFailed("network")
        assertEquals(LoadState.Loaded(listOf(pl1)), d.playlists)
        assertEquals(listOf(tile1), d.tiles)
        assertEquals("Couldn't refresh. Showing your last Home.", d.note)
    }

    @Test
    fun playlistsFailed_withoutSaved_isTodaysError() {
        val d = HomeData.start(null).playlistsFailed("network")
        assertEquals(LoadState.Failed("network"), d.playlists)
        assertNull(d.note)
    }

    @Test
    fun tilesFailed_withoutSaved_hidesTiles_playlistsStillShow() {
        val d = HomeData.start(null).playlistsLoaded(listOf(pl1)).tilesFailed("network")
        assertEquals(emptyList<HomeTile>(), d.tiles)
        assertEquals(LoadState.Loaded(listOf(pl1)), d.playlists)
        assertNull(d.note)
    }

    @Test
    fun tilesFailed_withSaved_keepsThemWithANote() {
        val d = HomeData.start(saved).tilesFailed("network")
        assertEquals(listOf(tile1), d.tiles)
        assertEquals("Couldn't refresh. Showing your last Home.", d.note)
    }

    @Test
    fun retrying_clearsTheNote_andTheError() {
        assertNull(HomeData.start(saved).playlistsFailed("x").retrying().note)
        assertEquals(LoadState.Loading, HomeData.start(null).playlistsFailed("x").retrying().playlists)
    }

    @Test
    fun snapshot_onlyWhenBothFresh() {
        val d = HomeData.start(saved)
        assertNull(d.snapshot())
        assertNull(d.tilesLoaded(listOf(tile2)).snapshot())
        assertEquals(HomeSnapshot(listOf(tile2), listOf(pl2)), d.tilesLoaded(listOf(tile2)).playlistsLoaded(listOf(pl2)).snapshot())
    }

    @Test
    fun tilesFailed_thenLoaded_clearsTheNote() {
        // a weak connection at start, then a good refresh a minute later: the note goes by itself
        val d = HomeData.start(saved).playlistsLoaded(listOf(pl2)).tilesFailed("network").tilesLoaded(listOf(tile2))
        assertNull(d.note)
    }

    @Test
    fun bothFailed_oneLoaded_keepsTheNote() {
        val d = HomeData.start(saved).tilesFailed("network").playlistsFailed("network").tilesLoaded(listOf(tile2))
        assertEquals(HomeData.NOTE, d.note)
        assertNull(d.playlistsLoaded(listOf(pl2)).note)
    }
}
