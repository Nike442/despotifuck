package io.github.nike442.despotifuck.engine

import io.github.nike442.despotifuck.spotify.PlayerState
import io.github.nike442.despotifuck.spotify.PlayingContext
import io.github.nike442.despotifuck.spotify.Repeat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ResumeTest {
    private val context = PlayingContext("spotify:playlist:fixtureP1", "playlist", "Fixture")
    private fun state(track: String?, ctx: PlayingContext?) = PlayerState(track, false, Repeat.OFF, ctx, emptyList())

    @Test
    fun plan_sameSongSameSpot() {
        assertEquals(
            Resume.Plan("spotify:playlist:fixtureP1", "spotify:track:fixtureNow1", 83_000L),
            Resume.plan(state("spotify:track:fixtureNow1", context), 83_000L),
        )
    }

    @Test
    fun plan_nearTheStart_fromTheStart() {
        assertEquals(0L, Resume.plan(state("spotify:track:fixtureNow1", context), 2_500L)?.positionMs)
    }

    @Test
    fun plan_withoutSongOrSource_nothing() {
        assertNull(Resume.plan(state(null, context), 83_000L))
        assertNull(Resume.plan(state("spotify:track:fixtureNow1", null), 83_000L))
        assertNull(Resume.plan(null, 83_000L))
    }
}
