package io.github.nike442.despotifuck.lyrics

import io.github.nike442.despotifuck.spotify.NamedUri
import io.github.nike442.despotifuck.spotify.TrackInfo
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LrcLibTest {
    private fun info(durationMs: Long = 215_000) = TrackInfo(
        uri = "spotify:track:fixtureNow1",
        title = "Fixture & Song?",
        artists = listOf(NamedUri("spotify:artist:fixtureAr1", "Fixture Artist"), NamedUri("spotify:artist:fixtureAr2", "Second")),
        album = NamedUri("spotify:album:fixtureAl1", "Fixture Album"),
        imageUrl = null,
        durationMs = durationMs,
    )

    @Test
    fun url_encodesAndUsesFirstArtistAndSeconds() {
        assertEquals(
            "https://lrclib.net/api/get?track_name=Fixture+%26+Song%3F&artist_name=Fixture+Artist&album_name=Fixture+Album&duration=215",
            LrcLib.url(info()),
        )
        assertEquals(true, LrcLib.url(info(215_600)).endsWith("&duration=216"))
    }

    @Test
    fun read_prefersSynced() {
        val json = """{"id":1,"instrumental":false,"plainLyrics":"a\nb","syncedLyrics":"[00:01.00]a\n[00:02.00]b"}"""
        assertEquals(LyricsText(true, listOf(LyricLine(1000, "a"), LyricLine(2000, "b"))), LrcLib.read(json))
    }

    @Test
    fun read_plainOnly_isUnsynced() {
        val json = """{"id":1,"instrumental":false,"plainLyrics":"a\nb","syncedLyrics":null}"""
        assertEquals(LyricsText(false, listOf(LyricLine(null, "a"), LyricLine(null, "b"))), LrcLib.read(json))
    }

    @Test
    fun read_instrumental_isNull() {
        assertNull(LrcLib.read("""{"id":1,"instrumental":true,"plainLyrics":null,"syncedLyrics":null}"""))
        assertNull(LrcLib.read("""{"id":1,"instrumental":false,"plainLyrics":"","syncedLyrics":""}"""))
    }

    @Test
    fun fetch_asksTheUrlAndReadsTheAnswer() = runTest {
        val asked = mutableListOf<String>()
        val text = LrcLib.fetch(info()) { url ->
            asked += url
            HttpAnswer(200, """{"instrumental":false,"plainLyrics":"a","syncedLyrics":null}""")
        }
        assertEquals(listOf(LrcLib.url(info())), asked)
        assertEquals(LyricsText(false, listOf(LyricLine(null, "a"))), text)
    }

    @Test
    fun fetch_404_isNull() = runTest {
        assertNull(LrcLib.fetch(info()) { HttpAnswer(404, """{"code":404,"name":"TrackNotFound"}""") })
    }

    @Test
    fun fetch_failure_isNull() = runTest {
        assertNull(LrcLib.fetch(info()) { null })
        assertNull(LrcLib.fetch(info()) { HttpAnswer(200, "<html>not json") })
        assertNull(LrcLib.fetch(info()) { HttpAnswer(500, "") })
    }
}
