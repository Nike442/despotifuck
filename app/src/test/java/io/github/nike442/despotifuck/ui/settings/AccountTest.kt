package io.github.nike442.despotifuck.ui.settings

import io.github.nike442.despotifuck.ui.home.HomeSnapshot
import io.github.nike442.despotifuck.ui.home.HomeStore
import io.github.nike442.despotifuck.ui.home.MapKeyValue
import io.github.nike442.despotifuck.ui.playlists.PlaylistEdits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountTest {
    @Test
    fun forgetAccount_clearsHomeAndRecent() {
        val homeKv = MapKeyValue()
        HomeStore(homeKv).save(HomeSnapshot(emptyList(), emptyList()))
        homeKv.put("other", "keep")
        val recentKv = MapKeyValue()
        recentKv.put(PlaylistEdits.KEY, "spotify:playlist:a\nspotify:playlist:b")
        recentKv.put("other", "keep")

        forgetAccount(HomeStore(homeKv), recentKv)

        assertNull(homeKv.get("home"))
        assertNull(recentKv.get(PlaylistEdits.KEY))
        assertEquals("keep", homeKv.get("other"))
        assertEquals("keep", recentKv.get("other"))
    }
}
