package io.github.nike442.despotifuck.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ErrorTextTest {
    private fun same(sentence: String, vararg codes: String) = codes.forEach { assertEquals(it, sentence, ErrorText.of(it)) }

    // 2026-12-15: a refused play showed "may have been removed", though the song was fine: the player wasn't ready
    @Test
    fun ofPlay_refusedPlayer_saysThePlayerIsNotReady() = listOf("http-404", "http-410").forEach {
        assertEquals(it, "Spotify's player isn't ready. Try again in a moment.", ErrorText.ofPlay(it))
    }

    @Test
    fun ofPlay_otherCodes_sayWhatOfSays() = listOf("timeout", "network", "http-403", "no-device", "http-500").forEach {
        assertEquals(it, ErrorText.of(it), ErrorText.ofPlay(it))
    }

    @Test
    fun of_stillStarting() = same("Spotify is still starting…", "no-session", "no-bridge")

    @Test
    fun of_noDevice() = same("The player is still loading. Try again in a few seconds.", "no-device")

    @Test
    fun of_timeout() = same("Spotify didn't answer. Try again.", "timeout")

    @Test
    fun of_network() = same("No internet connection. Check Wi-Fi or mobile data, then try again.", "network")

    @Test
    fun of_expired() = same("Spotify session expired. Try again.", "http-401")

    @Test
    fun of_notAllowed() = same("Spotify didn't allow that.", "http-403", "not-allowed")

    @Test
    fun of_notFound() = same("Spotify couldn't find this. It may have been removed.", "http-404", "not-found")

    @Test
    fun of_busy() = same("Spotify is busy. Wait a minute and try again.", "http-429")

    @Test
    fun of_serverTrouble() = same("Spotify is having trouble right now. Try again later.", "http-500", "http-503", "http-599")

    @Test
    fun of_spotifyChanged() = same(
        "Spotify changed something. Open Settings → Debug and copy the log.",
        "no-hash:fetchPlaylist", "api-error", "bad-response", "http-400", "bad-args", "unknown-fn", "not-a-query", "no-player",
    )

    @Test
    fun of_unknown_isPlain() {
        same("Something went wrong. Try again.", "weird-thing", "http-418", "http-600")
        assertFalse(ErrorText.of("weird-thing").contains("weird"))
    }
}
