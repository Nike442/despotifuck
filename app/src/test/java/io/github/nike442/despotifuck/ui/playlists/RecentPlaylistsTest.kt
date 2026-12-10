package io.github.nike442.despotifuck.ui.playlists

import io.github.nike442.despotifuck.spotify.EditablePlaylist
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentPlaylistsTest {
    private fun pl(id: String) = EditablePlaylist("spotify:playlist:$id", id, null, false)

    @Test
    fun used_movesToFrontWithoutDuplicates() {
        assertEquals(listOf("b", "a", "c"), RecentPlaylists.used(listOf("a", "b", "c"), "b"))
        assertEquals(listOf("d", "a"), RecentPlaylists.used(listOf("a"), "d"))
    }

    @Test
    fun used_keepsAtMostTwenty() {
        val r = RecentPlaylists.used((1..20).map { "p$it" }, "new")
        assertEquals(RecentPlaylists.MAX, r.size)
        assertEquals("new", r.first())
        assertEquals("p19", r.last())
    }

    @Test
    fun order_recentFirstThenSpotifysOrder() {
        val all = listOf(pl("a"), pl("b"), pl("c"), pl("d"))
        assertEquals(listOf("c", "a", "b", "d"), RecentPlaylists.order(all, listOf("spotify:playlist:c", "spotify:playlist:a")).map { it.name })
    }

    @Test
    fun order_ignoresGonePlaylists() {
        val all = listOf(pl("a"), pl("b"))
        assertEquals(listOf("b", "a"), RecentPlaylists.order(all, listOf("spotify:playlist:gone", "spotify:playlist:b")).map { it.name })
    }
}
