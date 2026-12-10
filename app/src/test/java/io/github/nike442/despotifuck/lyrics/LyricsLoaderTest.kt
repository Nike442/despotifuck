package io.github.nike442.despotifuck.lyrics

import io.github.nike442.despotifuck.spotify.CallResult
import io.github.nike442.despotifuck.spotify.NamedUri
import io.github.nike442.despotifuck.spotify.TrackInfo
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsLoaderTest {
    private val info = TrackInfo("spotify:track:fixtureNow1", "T", emptyList(), NamedUri("spotify:album:x", "A"), null, 1000)
    private val timed = LyricsText(true, listOf(LyricLine(1000, "timed")))
    private val plain = LyricsText(false, listOf(LyricLine(null, "plain")))
    private val timed2 = LyricsText(true, listOf(LyricLine(2000, "timed two")))
    private val plain2 = LyricsText(false, listOf(LyricLine(null, "plain two")))

    private val asked = mutableListOf<String>()

    private fun loader(spotify: CallResult<LyricsText?>, lrclib: LyricsText?, spotifyFirst: Boolean = true) = LyricsLoader(
        spotify = { asked += "spotify"; spotify },
        lrclib = { asked += "lrclib"; lrclib },
        spotifyFirst = spotifyFirst,
    )

    @Test
    fun load_spotifyTimed_neverAsksLrclib() = runTest {
        assertEquals(Lyrics.Found(timed, LyricsSource.SPOTIFY), loader(CallResult.Ok(timed), timed2).load(info))
        assertEquals(listOf("spotify"), asked)
    }

    @Test
    fun load_spotifyUntimed_prefersLrclibTimed() = runTest {
        assertEquals(Lyrics.Found(timed2, LyricsSource.LRCLIB), loader(CallResult.Ok(plain), timed2).load(info))
    }

    @Test
    fun load_spotifyUntimed_lrclibNone_showsSpotifyWords() = runTest {
        assertEquals(Lyrics.Found(plain, LyricsSource.SPOTIFY), loader(CallResult.Ok(plain), null).load(info))
    }

    @Test
    fun load_spotifyFailed_asksLrclib() = runTest {
        assertEquals(Lyrics.Found(plain2, LyricsSource.LRCLIB), loader(CallResult.Failed("timeout"), plain2).load(info))
        assertEquals(listOf("spotify", "lrclib"), asked)
    }

    @Test
    fun load_bothUntimed_prefersSpotify() = runTest {
        assertEquals(Lyrics.Found(plain, LyricsSource.SPOTIFY), loader(CallResult.Ok(plain), plain2).load(info))
    }

    @Test
    fun load_nothing_isNone() = runTest {
        assertEquals(Lyrics.None, loader(CallResult.Ok(null), null).load(info))
    }

    @Test
    fun load_lrclibFirst_spotifyOnlyWhenLrclibUntimed() = runTest {
        assertEquals(Lyrics.Found(timed2, LyricsSource.LRCLIB), loader(CallResult.Ok(timed), timed2, spotifyFirst = false).load(info))
        assertEquals(listOf("lrclib"), asked)
        asked.clear()
        assertEquals(Lyrics.Found(timed, LyricsSource.SPOTIFY), loader(CallResult.Ok(timed), plain2, spotifyFirst = false).load(info))
        assertEquals(listOf("lrclib", "spotify"), asked)
    }

    @Test
    fun lineAt_beforeFirstLine_isMinusOne() {
        assertEquals(-1, LyricsText(true, listOf(LyricLine(1000, "a"), LyricLine(5000, "b"))).lineAt(999))
    }

    @Test
    fun lineAt_betweenLines() {
        val t = LyricsText(true, listOf(LyricLine(1000, "a"), LyricLine(5000, ""), LyricLine(9000, "c")))
        assertEquals(listOf(0, 0, 1, 1, 2), listOf(1000L, 4999L, 5000L, 8999L, 60_000L).map { t.lineAt(it) })
    }

    @Test
    fun lineAt_unsynced_isMinusOne() {
        assertEquals(-1, plain.lineAt(5000))
    }
}
