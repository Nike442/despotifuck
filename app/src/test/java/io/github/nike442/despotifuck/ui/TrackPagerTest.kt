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

    // ---- M3b: edits keep the next offset right, because Spotify's list shifts too ----

    private fun loaded100of250() = TrackPager().append(page(0, 100, 250))

    @Test
    fun without_shiftsTheNextOffsetBack() {
        val p = loaded100of250().without(5)
        assertEquals(99, p.items.size)
        assertEquals(99, p.nextOffset())
        assertEquals(249, p.total)
        assertEquals("spotify:track:t6", p.items[5].uri)
    }

    @Test
    fun without_dropsEveryLoadedCopy() {
        // Spotify removes a song by song: every copy goes
        val pager = loaded100of250()
        val twice = pager.copy(items = pager.items.toMutableList().also { it[50] = it[5] })
        val p = twice.without(5)
        assertEquals(98, p.items.size)
        assertEquals(98, p.nextOffset())
        assertEquals(248, p.total)
        assertEquals(false, p.items.any { it.uri == "spotify:track:t5" })
    }

    @Test
    fun inserted_putsTheRowBack() {
        val before = loaded100of250()
        val row = before.items[5]
        val p = before.without(5).inserted(row.copy(uid = null), 5)
        assertEquals("spotify:track:t5", p.items[5].uri)
        assertEquals(100, p.nextOffset())
        assertEquals(250, p.total)
        assertEquals(100, before.without(5).inserted(row, 500).items.size) // clamped to the end
    }

    @Test
    fun appended_whenAllLoaded_addsAtTheEnd() {
        val all = TrackPager().append(page(0, 3, 3))
        val song = TrackItem("spotify:track:new", null, "N", listOf("A"), "Al", null, 1_000, true)
        val p = all.appended(song)
        assertEquals("spotify:track:new", p.items.last().uri)
        assertEquals(4, p.total)
        assertNull(p.nextOffset())
    }

    @Test
    fun appended_whenMoreToLoad_onlyCounts() {
        val song = TrackItem("spotify:track:new", null, "N", listOf("A"), "Al", null, 1_000, true)
        val p = loaded100of250().appended(song)
        assertEquals(100, p.items.size)
        assertEquals(251, p.total)
        assertEquals(100, p.nextOffset())
    }

    // ---- review fix: a page that arrives after an edit made meanwhile is asked for again, not an error ----

    @Test
    fun take_pageAskedBeforeAnEdit_asksAgain() {
        val p = loaded100of250()
        val askedAt = p.nextOffset()!! // 100, then a row is removed while the page is on its way
        val (after, fit) = p.without(5).take(page(100, 100, 250), askedAt)
        assertEquals(PageFit.STALE, fit)
        assertEquals(99, after.nextOffset())
        assertEquals(99, after.items.size)
    }

    @Test
    fun take_rightPage_isAdded() {
        val p = loaded100of250()
        val (after, fit) = p.take(page(100, 100, 250), askedAt = 100)
        assertEquals(PageFit.ADDED, fit)
        assertEquals(200, after.items.size)
    }

    @Test
    fun take_otherPageThanAsked_isWrong() {
        val p = loaded100of250()
        val (after, fit) = p.take(page(0, 100, 250), askedAt = 100)
        assertEquals(PageFit.WRONG, fit)
        assertEquals(p, after)
    }
}
