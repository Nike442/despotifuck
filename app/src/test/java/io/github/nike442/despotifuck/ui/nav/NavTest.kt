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

    @Test
    fun push_artistThenAlbum_backReturnsStepByStep() {
        val artist = Route.Artist("spotify:artist:fixtureAr1", "Fixture Artist")
        val album = Route.Album("spotify:album:fixtureAl1", "Fixture Album")
        val nav = Nav.start().select(Tab.SEARCH).push(artist).push(album)
        assertEquals(album, nav.top)
        assertEquals(Tab.SEARCH, nav.tab)
        val back1 = nav.back()!!
        assertEquals(artist, back1.top)
        assertEquals(Tab.SEARCH, back1.tab)
        assertEquals(Nav(listOf(Route.Search)), back1.back())
    }

    @Test
    fun selectSettings_isItsOwnTab() {
        val nav = Nav.start().select(Tab.SETTINGS)
        assertEquals(Nav(listOf(Route.Settings)), nav)
        assertEquals(Tab.SETTINGS, nav.tab)
    }

    @Test
    fun settingsRoot_backGoesHome() {
        assertEquals(Nav.start(), Nav.start().select(Tab.SETTINGS).back())
    }

    @Test
    fun debugFromSettings_backReturnsToSettings() {
        val nav = Nav.start().select(Tab.SETTINGS).push(Route.Debug)
        assertEquals(Tab.SETTINGS, nav.tab)
        assertEquals(Nav(listOf(Route.Settings)), nav.back())
    }

    @Test
    fun select_tab_dropsArtistAndAlbum() {
        val nav = Nav(listOf(Route.Search, Route.Artist("spotify:artist:a", "A"), Route.Album("spotify:album:b", "B")))
        assertEquals(Nav(listOf(Route.Search)), nav.select(Tab.SEARCH))
        assertEquals(Nav.start(), nav.select(Tab.HOME))
    }

    @Test
    fun customization_isPushedFromSettings_backReturnsToSettings() {
        val nav = Nav.start().select(Tab.SETTINGS).push(Route.Customization)
        assertEquals(Tab.SETTINGS, nav.tab)
        assertEquals(Route.Settings, nav.back()!!.top)
    }
}
