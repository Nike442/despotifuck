package io.github.nike442.despotifuck.ui.playlists

import io.github.nike442.despotifuck.spotify.TrackItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class SuggestionsTest {
    private fun t(id: String) = TrackItem("spotify:track:$id", null, "T", listOf("A"), "Al", null, 1_000, true)

    @Test
    fun loaded_remembersShownIds() {
        val s = Suggestions().loaded(listOf(t("s1"), t("s2")))
        assertEquals(listOf("s1", "s2"), s.tracks!!.map { it.uri.substringAfterLast(':') })
        assertEquals(listOf("s1", "s2"), s.shown)
    }

    @Test
    fun refresh_skipsEverySongShownSoFar() {
        val s = Suggestions().loaded(listOf(t("s1"), t("s2"))).loaded(listOf(t("s3")))
        assertEquals(listOf("s1", "s2", "s3"), s.skipIds)
        assertEquals(listOf("spotify:track:s3"), s.tracks!!.map { it.uri })
    }

    @Test
    fun shown_keepsAtMost200() {
        var s = Suggestions()
        repeat(21) { batch -> s = s.loaded((0 until 10).map { t("b${batch}x$it") }) }
        assertEquals(Suggestions.SHOWN_MAX, s.shown.size)
        assertEquals("b1x0", s.shown.first()) // the oldest ten were dropped
        assertEquals("b20x9", s.shown.last())
    }

    @Test
    fun added_leavesTheSuggestions() {
        val s = Suggestions().loaded(listOf(t("s1"), t("s2"))).adding("spotify:track:s1")!!.added("spotify:track:s1")
        assertEquals(listOf("spotify:track:s2"), s.tracks!!.map { it.uri })
        assertEquals(emptySet<String>(), s.busy)
    }

    @Test
    fun adding_whileBusy_isNull() {
        val busy = Suggestions().loaded(listOf(t("s1"))).adding("spotify:track:s1")!!
        assertEquals(setOf("spotify:track:s1"), busy.busy)
        assertNull(busy.adding("spotify:track:s1"))
        val failed = busy.addFailed("spotify:track:s1")
        assertEquals(emptySet<String>(), failed.busy)
        assertEquals(1, failed.tracks!!.size)
    }

    @Test
    fun empty_isHidden_failed_isVisible() {
        assertEquals(false, Suggestions().visible)
        assertEquals(false, Suggestions().loaded(emptyList()).visible)
        assertEquals(true, Suggestions().loaded(listOf(t("s1"))).visible)
        assertEquals(true, Suggestions().loadFailed().visible)
        assertEquals(false, Suggestions().loadFailed().loaded(emptyList()).failed)
    }

    @Test
    fun addingTheLastOne_staysVisible_andAsksForMore() {
        // 2026-12-13: the section vanished once all ten were added, until the playlist was opened again
        val s = Suggestions().loaded(listOf(t("s1"))).added("spotify:track:s1")
        assertTrue(s.emptied)
        assertTrue(s.visible)
    }

    @Test
    fun anEmptyAnswer_staysHidden() {
        val s = Suggestions().loaded(emptyList())
        assertFalse(s.emptied)
        assertFalse(s.visible)
    }

    @Test
    fun newSongsAfterEmptying_endIt() {
        val s = Suggestions().loaded(listOf(t("s1"))).added("spotify:track:s1").loaded(listOf(t("s2")))
        assertFalse(s.emptied)
        assertTrue(s.visible)
    }
}
