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
    fun retryWhileStarting_canAlsoWaitForTheNewPlayersDevice() = runTest {
        var calls = 0
        val r = retryWhileStarting(alsoWaitFor = setOf("no-device"), delayMs = { delays += it }) {
            calls++
            if (calls < 3) CallResult.Failed("no-device") else CallResult.Ok(1)
        }
        assertEquals(CallResult.Ok(1), r)
        assertEquals(3, calls)
        assertEquals(CallResult.Failed("no-device"), retryWhileStarting<Int>(delayMs = { delays += it }) { CallResult.Failed("no-device") })
    }

    @Test
    fun retryOnce_failedOnce_triesAgainAfterThePause() = runTest {
        var calls = 0
        val r = retryOnce(pauseMs = 2_000, delayMs = { delays += it }) {
            calls++
            if (calls == 1) CallResult.Failed("timeout") else CallResult.Ok(7)
        }
        assertEquals(CallResult.Ok(7), r)
        assertEquals(2, calls)
        assertEquals(listOf(2_000L), delays)
    }

    @Test
    fun retryOnce_failsTwice_givesUp() = runTest {
        var calls = 0
        val r = retryOnce<Int>(delayMs = { delays += it }) { calls++; CallResult.Failed("http-500") }
        assertEquals(CallResult.Failed("http-500"), r)
        assertEquals(2, calls)
    }

    @Test
    fun retryOnce_notFoundOrOk_returnsAtOnce() = runTest {
        var calls = 0
        assertEquals(CallResult.Failed("not-found"), retryOnce<Int>(delayMs = { delays += it }) { calls++; CallResult.Failed("not-found") })
        assertEquals(CallResult.Ok(1), retryOnce(delayMs = { delays += it }) { calls++; CallResult.Ok(1) })
        assertEquals(2, calls)
        assertEquals(emptyList<Long>(), delays)
    }

    @Test
    fun toLoadState_mapsResults() {
        assertEquals(LoadState.Loaded(1), CallResult.Ok(1).toLoadState())
        assertEquals(LoadState.Failed("timeout"), CallResult.Failed("timeout").toLoadState())
    }

    @Test
    fun refreshFailed_keepsWhatWasShown() {
        val shown: LoadState<String> = LoadState.Loaded("fixture name")
        assertEquals(shown, shown.refreshedWith(LoadState.Failed("timeout")))
    }

    @Test
    fun refreshLoaded_replaces() {
        val shown: LoadState<String> = LoadState.Loaded("old")
        assertEquals(LoadState.Loaded("new"), shown.refreshedWith(LoadState.Loaded("new")))
    }

    @Test
    fun firstLoadFailed_showsTheError() {
        assertEquals(LoadState.Failed("timeout"), (LoadState.Loading as LoadState<String>).refreshedWith(LoadState.Failed("timeout")))
        assertEquals(LoadState.Failed("network"), (LoadState.Failed("timeout") as LoadState<String>).refreshedWith(LoadState.Failed("network")))
    }
}
