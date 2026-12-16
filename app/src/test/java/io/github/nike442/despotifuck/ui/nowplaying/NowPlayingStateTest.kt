package io.github.nike442.despotifuck.ui.nowplaying

import io.github.nike442.despotifuck.lyrics.LyricLine
import io.github.nike442.despotifuck.lyrics.Lyrics
import io.github.nike442.despotifuck.lyrics.LyricsSource
import io.github.nike442.despotifuck.lyrics.LyricsText
import io.github.nike442.despotifuck.spotify.NamedUri
import io.github.nike442.despotifuck.spotify.PlayerState
import io.github.nike442.despotifuck.spotify.Repeat
import io.github.nike442.despotifuck.spotify.TrackInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NowPlayingStateTest {
    private val a = "spotify:track:fixtureA"
    private val b = "spotify:track:fixtureB"
    private fun info(uri: String) =
        TrackInfo(uri, "T", listOf(NamedUri("spotify:artist:fixtureAr", "X")), NamedUri("spotify:album:fixtureAl", "Y"), null, 215_000)
    private val lyrics = Lyrics.Found(LyricsText(true, listOf(LyricLine(1000, "l"))), LyricsSource.SPOTIFY)
    private val player = PlayerState(a, false, Repeat.OFF, null, emptyList())
    private fun full(uri: String = a) = NowPlayingState().song(uri).withInfo(uri, info(uri)).withLiked(uri, true)
        .withVideo(uri, "https://canvaz.scdn.co/fixture.mp4").withLyrics(uri, lyrics).withPlayer(player).titled("T")

    @Test
    fun song_newUri_clearsTheOldSongsDetails() {
        assertEquals(NowPlayingState(uri = b, player = player, title = "T"), full().likeTapped().song(b))
    }

    @Test
    fun song_sameUri_keepsEverything() {
        val s = full()
        assertEquals(s, s.song(a))
        assertEquals(info(a), s.info)
        assertEquals(true, s.liked)
        assertEquals(lyrics, s.lyrics)
        assertEquals("https://canvaz.scdn.co/fixture.mp4", s.videoUrl)
    }

    @Test
    fun withLyrics_dropsAnAnswerForAnOlderSong() {
        val s = NowPlayingState().song(b)
        assertEquals(s, s.withLyrics(a, lyrics))
    }

    @Test
    fun withLiked_dropsAnAnswerForAnOlderSong() {
        val s = NowPlayingState().song(b)
        assertEquals(s, s.withLiked(a, true))
    }

    @Test
    fun withVideo_dropsAnAnswerForAnOlderSong() {
        val s = NowPlayingState().song(b)
        assertEquals(s, s.withVideo(a, "https://canvaz.scdn.co/fixture.mp4"))
    }

    @Test
    fun withInfo_dropsAnAnswerForAnOlderSong() {
        val s = NowPlayingState().song(b)
        assertEquals(s, s.withInfo(a, info(a)))
    }

    @Test
    fun ad_hidesSongDetails() {
        val s = full()
        assertTrue(s.showsSongDetails)
        assertFalse(s.ad(true).showsSongDetails)
        assertTrue(s.ad(true).ad(false).showsSongDetails)
        assertFalse(NowPlayingState().showsSongDetails)
    }

    @Test
    fun likeTapped_flipsAndMarksBusy() {
        val s = full().likeTapped()
        assertEquals(false, s.liked)
        assertTrue(s.likeBusy)
    }

    @Test
    fun likeTapped_unknown_doesNothing() {
        val s = NowPlayingState().song(a)
        assertEquals(s, s.likeTapped())
    }

    @Test
    fun likeTapped_whileBusy_isIgnored() {
        val s = full().likeTapped()
        assertEquals(s, s.likeTapped())
    }

    @Test
    fun likeTapped_duringAnAd_doesNothing() {
        val s = full().ad(true)
        assertEquals(s, s.likeTapped())
    }

    @Test
    fun likeDone_ok_clearsBusy() {
        val s = full().likeTapped().likeDone(a, ok = true)
        assertEquals(false, s.liked)
        assertFalse(s.likeBusy)
        assertNull(s.message)
    }

    @Test
    fun likeDone_failed_rollsBackAndSaysSo() {
        val s = full().likeTapped().likeDone(a, ok = false)
        assertEquals(true, s.liked)
        assertFalse(s.likeBusy)
        assertEquals("Couldn't update Liked Songs", s.message)
    }

    @Test
    fun likeDone_forAnOlderSong_leavesTheNewSongAlone() {
        val onB = full().likeTapped().song(b).withInfo(b, info(b)).withLiked(b, false).likeTapped()
        assertEquals(onB, onB.likeDone(a, ok = true))
        val failed = onB.likeDone(a, ok = false)
        assertEquals(true, failed.liked)
        assertTrue(failed.likeBusy)
        assertEquals("Couldn't update Liked Songs", failed.message)
    }

    @Test
    fun repeatTapped_cycles() {
        val s = full()
        assertEquals(
            listOf(Repeat.CONTEXT, Repeat.TRACK, Repeat.OFF),
            listOf(s.repeatTapped(), s.repeatTapped().repeatTapped(), s.repeatTapped().repeatTapped().repeatTapped()).map { it.player!!.repeat },
        )
        assertEquals(NowPlayingState(), NowPlayingState().repeatTapped())
    }

    @Test
    fun shuffleTapped_flips() {
        assertEquals(true, full().shuffleTapped().player!!.shuffle)
        assertEquals(false, full().shuffleTapped().shuffleTapped().player!!.shuffle)
        assertEquals(NowPlayingState(), NowPlayingState().shuffleTapped())
    }

    @Test
    fun showsSongDetails_needsTheSongsOwnTitle() {
        assertTrue(full().showsSongDetails)
        assertFalse(full().titled("Another Song").showsSongDetails) // the id belongs to another song
        assertFalse(NowPlayingState().song(a).titled("T").showsSongDetails) // not confirmed yet
    }

    @Test
    fun likeTapped_songNotConfirmed_doesNothing() {
        val s = full().titled("Another Song")
        assertEquals(s, s.likeTapped())
    }

    @Test
    fun likeTap_sendsTheNewValueOnce() {
        val (first, send) = full().likeTap()
        assertEquals(NowPlayingState.LikeSend(a, false), send)
        val (second, again) = first.likeTap() // a second tap before Spotify answers
        assertNull(again)
        assertEquals(first, second)
    }

    @Test
    fun likeTap_unconfirmedSong_sendsNothing() {
        val s = full().titled("Another Song")
        assertEquals(s to null, s.likeTap())
    }

    // ---- SeekMath ----

    @Test
    fun target_clampsToTheEnd() {
        assertEquals(214_000L, SeekMath.target(1f, 215_000))
        assertEquals(214_000L, SeekMath.target(1.5f, 215_000))
        assertEquals(107_500L, SeekMath.target(0.5f, 215_000))
    }

    @Test
    fun target_clampsBelowZero() {
        assertEquals(0L, SeekMath.target(-0.2f, 215_000))
        assertEquals(0L, SeekMath.target(0.9f, 800)) // shorter than the end guard
    }

    @Test
    fun target_unknownDuration_isZero() {
        assertEquals(0L, SeekMath.target(0.5f, 0))
        assertEquals(0L, SeekMath.target(0.5f, -1))
    }

    @Test
    fun shown_dragWins() {
        assertEquals(9_000L, SeekMath.shown(5_000, 9_000, SeekMath.Held(20_000, 0), nowMs = 100))
        assertEquals(5_000L, SeekMath.shown(5_000, null, null, nowMs = 100))
    }

    @Test
    fun shown_holdsTheTargetUntilReported() {
        val held = SeekMath.Held(60_000, sinceMs = 1_000)
        assertEquals(60_000L, SeekMath.shown(5_000, null, held, nowMs = 1_500))
        assertEquals(59_000L, SeekMath.shown(59_000, null, held, nowMs = 1_800))
        assertEquals(61_400L, SeekMath.shown(61_400, null, held, nowMs = 1_800))
    }

    @Test
    fun shown_dropsTheHoldAfterTwoSeconds() {
        val held = SeekMath.Held(60_000, sinceMs = 1_000)
        assertEquals(60_000L, SeekMath.shown(5_000, null, held, nowMs = 2_999))
        assertEquals(5_000L, SeekMath.shown(5_000, null, held, nowMs = 3_000))
    }

    // stress review 2026-12-15: a failure arriving late (the player rebuild takes up to ~20 s) put back the whole old
    // player state, undoing a repeat change that had worked

    @Test
    fun shuffleFailed_undoesOnlyShuffle() {
        val s = NowPlayingState(player = player)
        val back = s.shuffleTapped().repeatTapped().shuffleFailed(wanted = true)
        assertFalse(back.player!!.shuffle)
        assertEquals(Repeat.OFF.next(), back.player!!.repeat)
        assertEquals(NowPlayingState.COMMAND_FAILED, back.message)
    }

    @Test
    fun shuffleFailed_afterANewerTap_keepsTheNewerValue() {
        val s = NowPlayingState(player = player).shuffleTapped().shuffleTapped() // on, then off again
        assertFalse(s.shuffleFailed(wanted = true).player!!.shuffle)
        assertNull(s.shuffleFailed(wanted = true).message) // nothing to undo: no message
    }

    @Test
    fun repeatFailed_undoesOnlyRepeat() {
        val s = NowPlayingState(player = player)
        val back = s.repeatTapped().shuffleTapped().repeatFailed(wanted = Repeat.OFF.next(), was = Repeat.OFF)
        assertEquals(Repeat.OFF, back.player!!.repeat)
        assertTrue(back.player!!.shuffle)
    }
}
