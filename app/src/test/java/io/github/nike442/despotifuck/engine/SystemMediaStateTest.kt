package io.github.nike442.despotifuck.engine

import android.media.session.PlaybackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemMediaStateTest {
    private fun media(
        title: String = "T",
        playing: Boolean = true,
        positionMs: Long = 1_000,
        durationMs: Long = 200_000,
    ) = MediaState(title, "A", "B", playing, positionMs, durationMs)

    @Test
    fun playingTrack_isPlayingAtNormalSpeed() {
        val p = SystemMediaState.playback(media())
        assertEquals(PlaybackState.STATE_PLAYING, p.state)
        assertEquals(1f, p.speed, 0f)
        assertEquals(1_000L, p.positionMs)
    }

    @Test
    fun pausedTrack_isPausedAndStill() {
        val p = SystemMediaState.playback(media(playing = false))
        assertEquals(PlaybackState.STATE_PAUSED, p.state)
        assertEquals(0f, p.speed, 0f)
    }

    @Test
    fun noTrackYet_isNone() {
        assertEquals(PlaybackState.STATE_NONE, SystemMediaState.playback(media(title = "")).state)
    }

    /** The watch (and every other controller) only enables the buttons the session says it handles. */
    @Test
    fun transportButtons_areAlwaysOffered() {
        val needed = listOf(
            PlaybackState.ACTION_PLAY,
            PlaybackState.ACTION_PAUSE,
            PlaybackState.ACTION_PLAY_PAUSE,
            PlaybackState.ACTION_SKIP_TO_NEXT,
            PlaybackState.ACTION_SKIP_TO_PREVIOUS,
        )
        for (m in listOf(media(), media(playing = false), media(title = ""))) {
            val actions = SystemMediaState.playback(m).actions
            needed.forEach { assertTrue("action $it missing for $m", (actions and it) != 0L) }
        }
    }

    @Test
    fun position_clampedToDuration() {
        assertEquals(200_000L, SystemMediaState.playback(media(positionMs = 250_000)).positionMs)
    }

    @Test
    fun negativePosition_becomesZero() {
        assertEquals(0L, SystemMediaState.playback(media(positionMs = -1)).positionMs)
    }

    @Test
    fun unknownDuration_doesNotClampPosition() {
        assertEquals(250_000L, SystemMediaState.playback(media(positionMs = 250_000, durationMs = 0)).positionMs)
    }

    @Test
    fun zeroOrNegativeDuration_isUnknown() {
        assertNull(SystemMediaState.durationMs(media(durationMs = 0)))
        assertNull(SystemMediaState.durationMs(media(durationMs = -5)))
        assertEquals(200_000L, SystemMediaState.durationMs(media()))
    }

    @Test
    fun card_hiddenUntilThereIsATrack() {
        assertEquals(CardMode.HIDDEN, SystemMediaState.card(media(title = "")))
    }

    @Test
    fun card_keepsTheServiceInForegroundWhilePlaying() {
        assertEquals(CardMode.PLAYING, SystemMediaState.card(media()))
    }

    @Test
    fun card_staysVisibleWhenPaused() {
        assertEquals(CardMode.PAUSED, SystemMediaState.card(media(playing = false)))
    }

    @Test
    fun notificationButtons_sendPlayerCommands() {
        assertEquals(PlayerCommand.PLAY, SystemMediaState.commandFor(SystemMediaState.BUTTON_PLAY))
        assertEquals(PlayerCommand.PAUSE, SystemMediaState.commandFor(SystemMediaState.BUTTON_PAUSE))
        assertEquals(PlayerCommand.NEXT, SystemMediaState.commandFor(SystemMediaState.BUTTON_NEXT))
        assertEquals(PlayerCommand.PREV, SystemMediaState.commandFor(SystemMediaState.BUTTON_PREV))
    }

    @Test
    fun otherIntents_areNotCommands() {
        assertNull(SystemMediaState.commandFor(null))
        assertNull(SystemMediaState.commandFor("android.intent.action.MAIN"))
    }
}
