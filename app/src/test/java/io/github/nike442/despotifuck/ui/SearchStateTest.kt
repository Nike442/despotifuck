package io.github.nike442.despotifuck.ui

import io.github.nike442.despotifuck.spotify.SearchResults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchStateTest {
    private fun results(query: String) = SearchResults(query, null, emptyList(), emptyList(), emptyList(), emptyList())

    @Test
    fun of_trimsAndCollapsesSpaces() {
        assertEquals("daft punk", SearchQuery.of("  daft   punk "))
        assertEquals("daft punk", SearchQuery.of("daft\tpunk\n"))
    }

    @Test
    fun of_blank_isNull() {
        assertNull(SearchQuery.of(""))
        assertNull(SearchQuery.of("   "))
        assertNull(SearchQuery.of("\n"))
    }

    @Test
    fun of_capsLength() {
        assertEquals(100, SearchQuery.MAX)
        assertEquals(100, SearchQuery.of("a".repeat(300))!!.length)
    }

    @Test
    fun of_capNeverSplitsAnEmoji() {
        // 99 letters + 🎸 (two chars) would be cut inside the emoji at 100
        assertEquals("a".repeat(99), SearchQuery.of("a".repeat(99) + "🎸"))
    }

    @Test
    fun of_keepsSymbolsAndEmoji() {
        assertEquals("AC/DC \"live\" 🎸", SearchQuery.of("AC/DC \"live\" 🎸"))
    }

    @Test
    fun accept_showsResultsForTheCurrentText() {
        val r = results("daft punk")
        assertEquals(r, SearchState().typed("daft punk").accept(r).results)
    }

    @Test
    fun accept_dropsResultsForAnOlderQuery() {
        val s = SearchState().typed("daft punk").accept(results("daft"))
        assertNull(s.results)
        assertEquals("daft punk", s.text)
    }

    @Test
    fun accept_clearsAnError() {
        val s = SearchState().typed("daft").failed("daft", "http-500").accept(results("daft"))
        assertNull(s.error)
        assertEquals(results("daft"), s.results)
    }

    @Test
    fun failed_dropsErrorsForAnOlderQuery() {
        assertNull(SearchState().typed("daft punk").failed("daft", "http-500").error)
        assertEquals("http-500", SearchState().typed("daft punk").failed("daft punk", "http-500").error)
    }

    @Test
    fun typed_blankClearsResultsAndError() {
        val s = SearchState().typed("daft").accept(results("daft")).typed("  ")
        assertEquals(SearchState("  "), s)
        assertEquals(SearchState(""), SearchState().typed("daft").failed("daft", "http-500").typed(""))
    }

    @Test
    fun typed_sameQueryKeepsResults() {
        val r = results("daft punk")
        val s = SearchState().typed("daft punk").accept(r).typed("daft punk ")
        assertEquals(r, s.results)
        assertEquals("daft punk ", s.text)
    }

    @Test
    fun typed_newQueryDropsOldResults() {
        val s = SearchState().typed("daft").accept(results("daft")).typed("daft punk")
        assertNull(s.results)
        assertNull(s.error)
    }
}
