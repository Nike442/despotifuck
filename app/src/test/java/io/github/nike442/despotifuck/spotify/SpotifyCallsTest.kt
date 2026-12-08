package io.github.nike442.despotifuck.spotify

import io.github.nike442.despotifuck.engine.PageMessage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SpotifyCallsTest {
    private val sent = mutableListOf<JSONObject>()

    private fun calls(sendWorks: Boolean = true) = SpotifyCalls(send = { sent += it; sendWorks })

    @Test
    fun call_sendsCommandWithIncreasingIds() = runTest {
        val c = calls()
        launch { c.call("me", JSONObject()) }
        launch { c.call("library.playlists", JSONObject().put("offset", 50)) }
        runCurrent()

        assertEquals(listOf(1, 2), sent.map { it.getInt("id") })
        assertEquals("call", sent[0].getString("cmd"))
        assertEquals("me", sent[0].getString("fn"))
        assertEquals("library.playlists", sent[1].getString("fn"))
        assertEquals(50, sent[1].getJSONObject("args").getInt("offset"))
        c.onResult(PageMessage.Result(1, "{}", null))
        c.onResult(PageMessage.Result(2, "{}", null))
    }

    @Test
    fun call_completesWithMatchingResult() = runTest {
        val c = calls()
        val answer = async { c.call("me", JSONObject()) }
        runCurrent()

        c.onResult(PageMessage.Result(1, """{"v":1,"userId":"u"}""", null))

        val ok = answer.await() as CallResult.Ok
        assertEquals("u", ok.value.getString("userId"))
    }

    @Test
    fun call_errorResult_givesFailed() = runTest {
        val c = calls()
        val answer = async { c.call("me", JSONObject()) }
        runCurrent()

        c.onResult(PageMessage.Result(1, null, "http-500"))

        assertEquals(CallResult.Failed("http-500"), answer.await())
    }

    @Test
    fun call_ignoresUnknownIds() = runTest {
        val c = calls()
        val answer = async { c.call("me", JSONObject()) }
        runCurrent()

        c.onResult(PageMessage.Result(99, "{}", null))
        runCurrent()
        assertFalse(answer.isCompleted)

        c.onResult(PageMessage.Result(1, "{}", null))
        assert(answer.await() is CallResult.Ok)
    }

    @Test
    fun call_timesOut() = runTest {
        val c = calls()
        val answer = async { c.call("me", JSONObject()) }

        advanceTimeBy(15_001)

        assertEquals(CallResult.Failed("timeout"), answer.await())
    }

    @Test
    fun call_whenSendFails_returnsNoBridge() = runTest {
        assertEquals(CallResult.Failed("no-bridge"), calls(sendWorks = false).call("me", JSONObject()))
    }
}
