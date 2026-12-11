package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundRulesTest {
    private val speaker = "speaker"
    private val buds = "bt"

    /** A rule that paused the song at volume zero, at time 0, on the speaker. */
    private fun paused(): VolumeRule {
        val r = VolumeRule()
        assertEquals(SoundAction.PAUSE, r.volumeChanged(0, playing = true, output = speaker, nowMs = 0, enabled = true))
        return r
    }

    @Test
    fun resumeWindow_isFiveMinutes() {
        assertEquals(300_000L, VOLUME_RESUME_MS)
    }

    @Test
    fun zeroWhilePlaying_pauses() {
        assertTrue(paused().pending)
    }

    @Test
    fun upWithinFiveMinutes_resumes() {
        val r = paused()
        assertEquals(SoundAction.PLAY, r.volumeChanged(5, playing = false, output = speaker, nowMs = 299_999, enabled = true))
        assertFalse(r.pending)
    }

    @Test
    fun upAfterFiveMinutes_doesNothing() {
        val r = paused()
        assertEquals(SoundAction.NONE, r.volumeChanged(5, playing = false, output = speaker, nowMs = 300_001, enabled = true))
        assertFalse(r.pending)
    }

    @Test
    fun zeroWhilePaused_doesNothing() {
        val r = VolumeRule()
        assertEquals(SoundAction.NONE, r.volumeChanged(0, playing = false, output = speaker, nowMs = 0, enabled = true))
        assertFalse(r.pending)
    }

    @Test
    fun upWithNothingPending_doesNothing() {
        assertEquals(SoundAction.NONE, VolumeRule().volumeChanged(7, playing = false, output = speaker, nowMs = 0, enabled = true))
    }

    @Test
    fun upOnAnotherOutput_cancels() {
        // earbuds at zero pulled out: the speaker's own volume is above zero, and must not start the song
        val r = paused()
        assertEquals(SoundAction.NONE, r.volumeChanged(8, playing = false, output = buds, nowMs = 1_000, enabled = true))
        assertFalse(r.pending)
        assertEquals(SoundAction.NONE, r.volumeChanged(9, playing = false, output = speaker, nowMs = 2_000, enabled = true))
    }

    @Test
    fun cancel_thenUp_doesNothing() {
        // Niko pressed pause (or play, next, previous) somewhere after the volume pause
        val r = paused()
        r.cancel()
        assertFalse(r.pending)
        assertEquals(SoundAction.NONE, r.volumeChanged(5, playing = false, output = speaker, nowMs = 1_000, enabled = true))
    }

    @Test
    fun switchedOff_doesNothing() {
        assertEquals(SoundAction.NONE, VolumeRule().volumeChanged(0, playing = true, output = speaker, nowMs = 0, enabled = false))
        val r = paused()
        assertEquals(SoundAction.NONE, r.volumeChanged(5, playing = false, output = speaker, nowMs = 1_000, enabled = false))
        assertFalse(r.pending)
    }

    @Test
    fun upWhileAlreadyPlaying_cancels() {
        val r = paused()
        assertEquals(SoundAction.NONE, r.volumeChanged(5, playing = true, output = speaker, nowMs = 1_000, enabled = true))
        assertFalse(r.pending)
    }

    @Test
    fun zeroAgainWhilePending_keepsTheFirstTime() {
        val r = paused()
        assertEquals(SoundAction.NONE, r.volumeChanged(0, playing = false, output = speaker, nowMs = 200_000, enabled = true))
        assertTrue(r.pending)
        assertEquals(SoundAction.NONE, r.volumeChanged(5, playing = false, output = speaker, nowMs = 310_000, enabled = true))
    }

    @Test
    fun anotherAppPlaying_cancels() {
        // our player stops being listed after the pause, then another app's sound starts
        val r = paused()
        r.playersChanged(1)
        r.playersChanged(0)
        r.playersChanged(1)
        assertFalse(r.pending)
    }

    @Test
    fun ourPausedPlayerStillListed_doesNotCancel() {
        val r = paused()
        r.playersChanged(1)
        r.playersChanged(1)
        assertTrue(r.pending)
        assertEquals(SoundAction.PLAY, r.volumeChanged(5, playing = false, output = speaker, nowMs = 1_000, enabled = true))
    }

    @Test
    fun anotherAppWhileOursStillListed_cancels() {
        val r = paused()
        r.playersChanged(1)
        r.playersChanged(2)
        assertFalse(r.pending)
    }

    @Test
    fun playersBeforeThePause_dontCount() {
        val r = VolumeRule()
        r.playersChanged(3)
        assertEquals(SoundAction.PAUSE, r.volumeChanged(0, playing = true, output = speaker, nowMs = 0, enabled = true))
        r.playersChanged(3)
        assertTrue(r.pending)
    }

    @Test
    fun pauseOnNoisy_onlyWhenOnAndPlaying() {
        assertTrue(pauseOnNoisy(enabled = true, playing = true))
        assertFalse(pauseOnNoisy(enabled = true, playing = false))
        assertFalse(pauseOnNoisy(enabled = false, playing = true))
        assertFalse(pauseOnNoisy(enabled = false, playing = false))
    }

    // M7 review: right after a press, the player's report lags; what was asked counts for a moment

    @Test
    fun pauseAsked_thenZeroBeforeThePlayerSaysSo_doesNothing() {
        val r = VolumeRule()
        r.asked(playing = false, nowMs = 0)
        assertEquals(SoundAction.NONE, r.volumeChanged(0, playing = true, output = speaker, nowMs = 200, enabled = true))
        assertFalse(r.pending)
    }

    @Test
    fun rulePause_upBeforeItLands_resumes() {
        val r = paused()
        r.asked(playing = false, nowMs = 0)
        assertEquals(SoundAction.PLAY, r.volumeChanged(1, playing = true, output = speaker, nowMs = 300, enabled = true))
    }

    @Test
    fun askedLongAgo_thePlayersReportCounts() {
        val r = VolumeRule()
        r.asked(playing = false, nowMs = 0)
        assertEquals(SoundAction.PAUSE, r.volumeChanged(0, playing = true, output = speaker, nowMs = 5_000, enabled = true))
    }
}
