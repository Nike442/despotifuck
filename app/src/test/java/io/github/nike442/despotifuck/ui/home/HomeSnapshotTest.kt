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

class HomeSnapshotTest {
    @Test
    fun roundTrip_keepsEverything() {
        val s = HomeSnapshot(listOf(tile1, tile2), listOf(pl1, pl2))
        assertEquals(s, HomeSnapshot.fromJson(s.toJson()))
    }

    @Test
    fun fromJson_damagedOrOldFormat_isNull() {
        assertNull(HomeSnapshot.fromJson("{"))
        assertNull(HomeSnapshot.fromJson(""))
        assertNull(HomeSnapshot.fromJson(null))
        assertNull(HomeSnapshot.fromJson("""{"v":2,"tiles":[],"playlists":[]}"""))
    }
}
