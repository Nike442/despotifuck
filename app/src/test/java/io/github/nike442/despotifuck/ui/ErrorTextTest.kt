package io.github.nike442.despotifuck.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ErrorTextTest {
    @Test
    fun of_stillStarting() {
        assertEquals("Spotify is still starting…", ErrorText.of("no-session"))
        assertEquals("Spotify is still starting…", ErrorText.of("no-bridge"))
    }

    @Test
    fun of_noDevice() {
        assertEquals("The player is still loading. Try again in a few seconds.", ErrorText.of("no-device"))
    }

    @Test
    fun of_timeout() {
        assertEquals("Spotify didn't answer. Try again.", ErrorText.of("timeout"))
    }

    @Test
    fun of_spotifyChanged() {
        val changed = "Spotify changed something. Open Settings → Debug and copy the log."
        listOf("no-hash:fetchPlaylist", "api-error", "bad-response", "http-400").forEach {
            assertEquals(it, changed, ErrorText.of(it))
        }
    }

    @Test
    fun of_expired() {
        assertEquals("Spotify session expired. Try again.", ErrorText.of("http-401"))
    }

    @Test
    fun of_other() {
        assertEquals("Something went wrong (network).", ErrorText.of("network"))
    }
}
