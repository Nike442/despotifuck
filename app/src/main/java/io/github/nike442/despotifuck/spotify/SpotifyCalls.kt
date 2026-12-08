package io.github.nike442.despotifuck.spotify

import io.github.nike442.despotifuck.engine.PageMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

sealed interface CallResult<out T> {
    data class Ok<T>(val value: T) : CallResult<T>
    data class Failed(val error: String) : CallResult<Nothing>
}

/** One request to the built-in extension's Spotify bridge (assets/dsf-ext/calls.js). */
fun interface Caller {
    suspend fun call(fn: String, args: JSONObject): CallResult<JSONObject>
}

/**
 * Sends {cmd:"call", id, fn, args} to the extension and waits for the {type:"result"} with the same id.
 * Errors: the extension's codes (http-401, no-session, …), plus no-bridge (no extension connection) and timeout.
 */
class SpotifyCalls(
    private val send: (JSONObject) -> Boolean,
    private val timeoutMs: Long = 15_000,
) : Caller {
    private val nextId = AtomicInteger(1)
    private val pending = ConcurrentHashMap<Int, CompletableDeferred<PageMessage.Result>>()

    override suspend fun call(fn: String, args: JSONObject): CallResult<JSONObject> {
        val id = nextId.getAndIncrement()
        val answer = CompletableDeferred<PageMessage.Result>()
        pending[id] = answer
        try {
            val msg = JSONObject().put("cmd", "call").put("id", id).put("fn", fn).put("args", args)
            if (!send(msg)) return CallResult.Failed("no-bridge")
            val r = withTimeoutOrNull(timeoutMs) { answer.await() } ?: return CallResult.Failed("timeout")
            return when {
                r.error != null -> CallResult.Failed(r.error)
                r.data == null -> CallResult.Failed("bad-response")
                else -> runCatching { JSONObject(r.data) }
                    .fold({ CallResult.Ok(it) }, { CallResult.Failed("bad-response") })
            }
        } finally {
            pending.remove(id)
        }
    }

    /** Hands an answer to the call waiting for it; answers nobody waits for are dropped. */
    fun onResult(r: PageMessage.Result) {
        pending[r.id]?.complete(r)
    }
}
