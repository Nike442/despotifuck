package io.github.nike442.despotifuck.ui.nowplaying

import io.github.nike442.despotifuck.spotify.PlayingContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NowPlayingTextTest {
    @Test
    fun linedUp_counts() {
        assertEquals("Nothing lined up", NowPlayingText.linedUp(0))
        assertEquals("1 song lined up", NowPlayingText.linedUp(1))
        assertEquals("12 songs lined up", NowPlayingText.linedUp(12))
    }

    @Test
    fun contextLabel_prefersSpotifysName() {
        assertEquals(
            "Fixture Playlist",
            NowPlayingText.contextLabel(PlayingContext("spotify:playlist:fixtureP1", "playlist", "Fixture Playlist"), "Known Name"),
        )
    }

    @Test
    fun contextLabel_usesAKnownPlaylistName() {
        assertEquals("Known Name", NowPlayingText.contextLabel(PlayingContext("spotify:playlist:fixtureP1", "playlist", null), "Known Name"))
        assertEquals("Known Name", NowPlayingText.contextLabel(PlayingContext("spotify:playlist:fixtureP1", "playlist", ""), "Known Name"))
    }

    @Test
    fun contextLabel_fallsBackToTheKindWord() {
        val words = mapOf(
            "playlist" to "Playlist", "album" to "Album", "artist" to "Artist",
            "liked" to "Liked Songs", "track" to "Song", "other" to "Spotify", "station" to "Spotify",
        )
        for ((kind, word) in words) {
            assertEquals(kind, word, NowPlayingText.contextLabel(PlayingContext("spotify:x:y", kind, null), null))
        }
    }

    @Test
    fun contextLabel_noContext_isNull() {
        assertNull(NowPlayingText.contextLabel(null, "Known Name"))
    }

    @Test
    fun follow_pausesFiveSecondsAfterAHandScroll() {
        assertTrue(NowPlayingText.follow(null, 1_000))
        assertFalse(NowPlayingText.follow(1_000, 5_999))
        assertTrue(NowPlayingText.follow(1_000, 6_000))
    }
}
