package io.github.nike442.despotifuck.ui

import io.github.nike442.despotifuck.spotify.Page
import io.github.nike442.despotifuck.spotify.PlaylistHeader
import io.github.nike442.despotifuck.spotify.TrackItem
import io.github.nike442.despotifuck.spotify.TrackPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackPagerTest {
    private val header = PlaylistHeader("Fixture Playlist A", "Fixture Owner", null)

    /** [count] songs kept out of [returned] items Spotify sent. */
    private fun page(offset: Int, count: Int, total: Int, returned: Int = count) = TrackPage(
        Page(
            offset, total,
            List(count) { TrackItem("spotify:track:t${offset + it}", null, "T", listOf("A"), "Al", null, 1_000, true) },
            next = offset + returned,
        ),
        "spotify:playlist:fixtureA",
        header,
    )

    @Test
    fun firstOffsetIsZero() {
        assertEquals(0, TrackPager().nextOffset())
    }

    @Test
    fun nextOffsetAdvancesByLimitNotItemCount() {
        val p = TrackPager().append(page(0, 98, 300, returned = 100)) // 2 episodes dropped
        assertEquals(100, p.nextOffset())
        assertEquals(98, p.items.size)
        assertEquals(300, p.total)
        assertEquals("spotify:playlist:fixtureA", p.contextUri)
        assertEquals(header, p.header)
    }

    @Test
    fun doneWhenOffsetReachesTotal() {
        val p = TrackPager().append(page(0, 100, 150)).append(page(100, 50, 150))
        assertNull(p.nextOffset())
        assertEquals(150, p.items.size)
        assertEquals("spotify:track:t149", p.items.last().uri)
        assertNull(TrackPager().append(page(0, 0, 0)).nextOffset())
    }

    @Test
    fun advancesByWhatSpotifyReturned() {
        // asked for 100, Spotify sent 50
        assertEquals(50, TrackPager().append(page(0, 50, 300)).nextOffset())
    }

    @Test
    fun emptyPageBeforeTotal_endsTheList() {
        val p = TrackPager().append(page(0, 100, 300)).append(page(100, 0, 300))
        assertNull(p.nextOffset())
        assertEquals(100, p.items.size)
    }

    @Test
    fun staleOrDuplicatePageIgnored() {
        val p = TrackPager().append(page(0, 100, 300))
        assertEquals(p, p.append(page(0, 100, 300)))
        assertEquals(p, p.append(page(200, 100, 300)))
    }
}
