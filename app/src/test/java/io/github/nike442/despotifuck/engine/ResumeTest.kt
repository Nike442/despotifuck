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

    @Test
    fun askedSpot_theNextResumeStartsThere() {
        // 2026-12-13: a lyric line tapped right after the player was rebuilt played from the paused spot instead
        val spot = AskedSpot()
        spot.ask(95_000)
        assertEquals(95_000L, spot.take(lastMs = 30_000))
    }

    @Test
    fun askedSpot_isUsedOnce() {
        val spot = AskedSpot()
        spot.ask(95_000)
        spot.take(lastMs = 30_000)
        assertEquals(40_000L, spot.take(lastMs = 40_000))
    }

    @Test
    fun askedSpot_nothingAsked_isTheLastSpot() {
        assertEquals(30_000L, AskedSpot().take(lastMs = 30_000))
    }

    @Test
    fun askedSpot_forgotten_isTheLastSpot() {
        // the song played meanwhile (another one was tapped): the spot was for the old page
        val spot = AskedSpot()
        spot.ask(95_000)
        spot.forget()
        assertEquals(30_000L, spot.take(lastMs = 30_000))
    }
}
