package io.github.nike442.despotifuck.ui

import io.github.nike442.despotifuck.spotify.CallResult
import kotlinx.coroutines.delay

sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>
    data class Loaded<T>(val value: T) : LoadState<T>
    data class Failed(val error: String) : LoadState<Nothing>
}

fun <T> CallResult<T>.toLoadState(): LoadState<T> = when (this) {
    is CallResult.Ok -> LoadState.Loaded(value)
    is CallResult.Failed -> LoadState.Failed(error)
}

/** A refresh's answer: a failed refresh keeps what was already loaded (Settings keeps the name it showed). */
fun <T> LoadState<T>.refreshedWith(next: LoadState<T>): LoadState<T> =
    if (this is LoadState.Loaded && next is LoadState.Failed) this else next

/** Errors that only mean the hidden web player hasn't finished starting. */
private val STARTING = setOf("no-session", "no-bridge")

/**
 * Runs [block], and again every [pauseMs] while it fails only because Spotify is still starting (or with one of the
 * errors in [alsoWaitFor], such as "no-device" while a rebuilt player's new page registers).
 */
suspend fun <T> retryWhileStarting(
    attempts: Int = 30,
    pauseMs: Long = 1_000,
    alsoWaitFor: Set<String> = emptySet(),
    delayMs: suspend (Long) -> Unit = { delay(it) },
    block: suspend () -> CallResult<T>,
): CallResult<T> {
    var r = block()
    var tries = 1
    while (r is CallResult.Failed && (r.error in STARTING || r.error in alsoWaitFor) && tries < attempts) {
        delayMs(pauseMs)
        r = block()
        tries++
    }
    return r
}

/** Runs [block]; when it fails for any reason but "not-found", once more after [pauseMs] (a passing network hiccup). */
suspend fun <T> retryOnce(
    pauseMs: Long = 2_000,
    delayMs: suspend (Long) -> Unit = { delay(it) },
    block: suspend () -> CallResult<T>,
): CallResult<T> {
    val r = block()
    if (r !is CallResult.Failed || r.error == "not-found") return r
    delayMs(pauseMs)
    return block()
}
