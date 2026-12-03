package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class ShortUrlTest {
    @Test
    fun dropsSchemeAndQuery() {
        assertEquals("accounts.spotify.com/en/login", shortUrl("https://accounts.spotify.com/en/login?continue=x&ubi=secret"))
    }

    @Test
    fun truncatesLongUrls() {
        val out = shortUrl("https://a.example/" + "x".repeat(200))
        assertEquals(91, out.length)
        assertEquals('…', out.last())
    }
}
