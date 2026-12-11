package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class SpikeStatsTest {
    @Test
    fun withoutSong_forgetsTheSongButKeepsTheRest() {
        val before = SpikeStats(
            title = "fixture title", artist = "fixture artist", playing = true, loggedIn = true,
            trackChanges = 3, adsMuted = 2, playerRestarts = 1, log = listOf("diag: kept"),
            positionMs = 5_000, durationMs = 9_000, positionAtMs = 7_000, inAd = true, trackUri = "spotify:track:fixtureT1",
        )
        val expected = SpikeStats(loggedIn = true, trackChanges = 3, adsMuted = 2, playerRestarts = 1, log = listOf("diag: kept"))
        assertEquals(expected, before.withoutSong())
    }
}
