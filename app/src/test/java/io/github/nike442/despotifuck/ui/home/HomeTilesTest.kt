package io.github.nike442.despotifuck.ui.home

import io.github.nike442.despotifuck.spotify.HomeTile
import io.github.nike442.despotifuck.spotify.TileKind
import io.github.nike442.despotifuck.ui.nav.Route
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeTilesTest {
    @Test
    fun routeFor_eachKind() {
        assertEquals(
            Route.Playlist("spotify:playlist:p1", "Gym"),
            routeFor(HomeTile(TileKind.Playlist, "spotify:playlist:p1", "Gym", null)),
        )
        assertEquals(
            Route.Album("spotify:album:a1", "Al"),
            routeFor(HomeTile(TileKind.Album, "spotify:album:a1", "Al", "https://i/a1")),
        )
        assertEquals(
            Route.Artist("spotify:artist:r1", "Ar"),
            routeFor(HomeTile(TileKind.Artist, "spotify:artist:r1", "Ar", null)),
        )
        assertEquals(Route.Liked, routeFor(HomeTile(TileKind.Liked, "spotify:user:u:collection", "Liked Songs", null)))
    }

    @Test
    fun settings_isAPushedPage_backReturnsHome() {
        val nav = io.github.nike442.despotifuck.ui.nav.Nav.start().push(Route.Settings)
        assertEquals(Route.Settings, nav.top)
        assertEquals(Route.Home, nav.back()?.top)
    }
}
