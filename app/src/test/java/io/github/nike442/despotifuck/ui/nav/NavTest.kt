package io.github.nike442.despotifuck.ui.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NavTest {
    @Test
    fun startsOnHome() {
        val nav = Nav.start()
        assertEquals(Route.Home, nav.top)
        assertEquals(Tab.HOME, nav.tab)
    }

    @Test
    fun pushThenBack_returnsToPrevious() {
        val nav = Nav.start().push(Route.Playlist("spotify:playlist:fixtureA", "Fixture Playlist A"))
        assertEquals(Route.Playlist("spotify:playlist:fixtureA", "Fixture Playlist A"), nav.top)
        assertEquals(Tab.HOME, nav.tab)
        assertEquals(Nav.start(), nav.back())
    }

    @Test
    fun selectTab_showsItsRoot() {
        val nav = Nav.start().push(Route.Debug).select(Tab.LIBRARY)
        assertEquals(Nav(listOf(Route.Library)), nav)
        assertEquals(Tab.LIBRARY, nav.tab)
        assertEquals(Route.Search, Nav.start().select(Tab.SEARCH).top)
    }

    @Test
    fun selectCurrentTab_popsToRoot() {
        val nav = Nav(listOf(Route.Library, Route.Liked))
        assertEquals(Tab.LIBRARY, nav.tab)
        assertEquals(Nav(listOf(Route.Library)), nav.select(Tab.LIBRARY))
    }

    @Test
    fun backAtLibraryRoot_goesHome() {
        assertEquals(Nav.start(), Nav(listOf(Route.Library)).back())
        assertEquals(Nav.start(), Nav(listOf(Route.Search)).back())
    }

    @Test
    fun backAtHomeRoot_returnsNull() {
        assertNull(Nav.start().back())
    }
}
