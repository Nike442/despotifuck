package io.github.nike442.despotifuck.ui.nowplaying

import io.github.nike442.despotifuck.spotify.PlayerState
import io.github.nike442.despotifuck.spotify.Repeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SongPickTest {
    private fun cluster(uri: String?, title: String?) = PlayerState(uri, false, Repeat.OFF, null, emptyList(), trackTitle = title)

    @Test
    fun signal_wins() {
        assertEquals("spotify:track:sig", SongPick.uri("spotify:track:sig", cluster("spotify:track:clu", "T"), "T"))
    }

    @Test
    fun fallback_onlyWhenItsTitleIsGeckos() {
        assertNull(SongPick.uri(null, cluster("spotify:track:old", "Old Song"), "New Song")) // Spotify still reports the old one
        assertEquals("spotify:track:new", SongPick.uri(null, cluster("spotify:track:new", "New Song"), "New Song"))
    }

    @Test
    fun fallback_withoutTitleOrState_isNull() {
        assertNull(SongPick.uri(null, cluster("spotify:track:clu", null), "T"))
        assertNull(SongPick.uri(null, cluster(null, "T"), "T"))
        assertNull(SongPick.uri(null, null, "T"))
        assertNull(SongPick.uri(null, cluster("spotify:track:clu", ""), ""))
    }
}
