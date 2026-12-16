package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundHoldTest {
    private val hold = ForegroundHold.HOLD_MS

    @Test
    fun playing_keepsTheForeground() {
        assertTrue(ForegroundHold().keep(CardMode.PLAYING, nowMs = 0))
    }

    @Test
    fun theBriefPauseBetweenSongs_keepsTheForeground() {
        // 2026-12-15: the player says "paused" for about a second between songs; leaving the foreground then meant
        // Android refused it back with the app off screen, stopped the service and cut the app's internet.
        val h = ForegroundHold()
        h.keep(CardMode.PLAYING, nowMs = 10_000)
        assertTrue(h.keep(CardMode.PAUSED, nowMs = 11_000))
        assertTrue(h.keep(CardMode.PLAYING, nowMs = 12_000))
    }

    @Test
    fun aLongPause_letsTheForegroundGo() {
        val h = ForegroundHold()
        h.keep(CardMode.PLAYING, nowMs = 0)
        assertTrue(h.keep(CardMode.PAUSED, nowMs = hold - 1))
        assertFalse(h.keep(CardMode.PAUSED, nowMs = hold))
    }

    @Test
    fun theHoldLastsAsLongAsTheVolumeResumeWindow() {
        // turning the volume up within VOLUME_RESUME_MS plays again, often with the app off screen
        assertTrue(ForegroundHold.HOLD_MS >= VOLUME_RESUME_MS)
    }

    @Test
    fun pausedWithoutHavingPlayed_isNotHeld() {
        assertFalse(ForegroundHold().keep(CardMode.PAUSED, nowMs = 1_000))
    }

    @Test
    fun noSong_letsTheForegroundGoAtOnce() {
        val h = ForegroundHold()
        h.keep(CardMode.PLAYING, nowMs = 0)
        assertFalse(h.keep(CardMode.HIDDEN, nowMs = 1))
        assertFalse(h.keep(CardMode.PAUSED, nowMs = 2)) // Log out forgot the song: nothing left to hold for
    }

    @Test
    fun releaseIn_saysWhenAHeldPauseEnds() {
        val h = ForegroundHold()
        h.keep(CardMode.PLAYING, nowMs = 0)
        assertNull(h.releaseInMs(nowMs = 0)) // playing: nothing to release
        h.keep(CardMode.PAUSED, nowMs = 1_000)
        assertEquals(hold - 1_000, h.releaseInMs(nowMs = 1_000))
        h.keep(CardMode.PAUSED, nowMs = hold)
        assertNull(h.releaseInMs(nowMs = hold)) // already let go
    }

    @Test
    fun aPauseInTheSameMillisecondAsTheLastPlay_stillEnds() {
        // review 2026-12-15: "just playing" was told by the time alone, so this pause was never let go
        val h = ForegroundHold()
        h.keep(CardMode.PLAYING, nowMs = 5_000)
        assertTrue(h.keep(CardMode.PAUSED, nowMs = 5_000))
        assertEquals(ForegroundHold.HOLD_MS, h.releaseInMs(nowMs = 5_000))
    }
}
