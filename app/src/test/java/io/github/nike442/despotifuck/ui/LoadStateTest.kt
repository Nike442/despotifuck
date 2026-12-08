package io.github.nike442.despotifuck.ui

import io.github.nike442.despotifuck.spotify.CallResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class LoadStateTest {
    private val delays = mutableListOf<Long>()

    @Test
    fun retryWhileStarting_retriesUntilSpotifyIsReady() = runTest {
        var calls = 0
        val r = retryWhileStarting(attempts = 5, pauseMs = 1_000, delayMs = { delays += it }) {
            calls++
            when (calls) {
                1 -> CallResult.Failed("no-bridge")
                2 -> CallResult.Failed("no-session")
                else -> CallResult.Ok(42)
            }
        }
        assertEquals(CallResult.Ok(42), r)
        assertEquals(3, calls)
        assertEquals(listOf(1_000L, 1_000L), delays)
    }

    @Test
    fun retryWhileStarting_givesUpAfterAttempts() = runTest {
        var calls = 0
        val r = retryWhileStarting<Int>(attempts = 3, delayMs = { delays += it }) { calls++; CallResult.Failed("no-session") }
        assertEquals(CallResult.Failed("no-session"), r)
        assertEquals(3, calls)
    }

    @Test
    fun retryWhileStarting_otherErrorsReturnAtOnce() = runTest {
        var calls = 0
        val r = retryWhileStarting<Int>(delayMs = { delays += it }) { calls++; CallResult.Failed("http-500") }
        assertEquals(CallResult.Failed("http-500"), r)
        assertEquals(1, calls)
        assertEquals(emptyList<Long>(), delays)
    }

    @Test
    fun toLoadState_mapsResults() {
        assertEquals(LoadState.Loaded(1), CallResult.Ok(1).toLoadState())
        assertEquals(LoadState.Failed("timeout"), CallResult.Failed("timeout").toLoadState())
    }
}
