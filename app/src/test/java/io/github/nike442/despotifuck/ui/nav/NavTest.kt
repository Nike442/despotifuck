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

    // M7: the first tab in Niko's order is where the app opens and where Back from another tab lands

    @Test
    fun start_withSettingsFirst_opensSettings() {
        val nav = Nav.start(Tab.SETTINGS)
        assertEquals(Route.Settings, nav.top)
        assertEquals(Tab.SETTINGS, nav.tab)
    }

    @Test
    fun back_fromAnotherTabsRoot_goesToTheFirstTab() {
        assertEquals(Route.Search, Nav.start(Tab.SEARCH).select(Tab.HOME).back()!!.top)
    }

    @Test
    fun back_atTheFirstTabsRoot_closes() {
        assertNull(Nav.start(Tab.SEARCH).back())
    }

    @Test
    fun select_andPush_keepTheFirstTab() {
        assertEquals(Tab.LIBRARY, Nav.start(Tab.LIBRARY).select(Tab.HOME).first)
        assertEquals(Tab.LIBRARY, Nav.start(Tab.LIBRARY).push(Route.Liked).first)
    }

    @Test
    fun withFirst_changesWhereBackLands() {
        assertEquals(Route.Search, Nav.start().select(Tab.LIBRARY).withFirst(Tab.SEARCH).back()!!.top)
        assertEquals(Route.Search, Nav.start().withFirst(Tab.SEARCH).back()!!.top)
    }

    @Test
    fun back_withSettingsFirst_goesToSettingsThenCloses() {
        val nav = Nav.start(Tab.SETTINGS).select(Tab.HOME).push(Route.Playlist("spotify:playlist:p", "P"))
        val one = nav.back()!!
        assertEquals(Route.Home, one.top)
        val two = one.back()!!
        assertEquals(Route.Settings, two.top)
        assertNull(two.back())
    }
}
