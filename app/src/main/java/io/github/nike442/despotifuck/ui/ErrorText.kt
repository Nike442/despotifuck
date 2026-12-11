package io.github.nike442.despotifuck.ui

/** A bridge error code (see SpotifyCalls / calls.js) in plain words. */
object ErrorText {
    private const val CHANGED = "Spotify changed something. Open Settings → Debug and copy the log."

    fun of(code: String): String = when {
        code == "no-session" || code == "no-bridge" -> "Spotify is still starting…"
        code == "no-device" -> "The player is still loading. Try again in a few seconds."
        code == "timeout" -> "Spotify didn't answer. Try again."
        code == "http-401" -> "Spotify session expired. Try again."
        code.startsWith("no-hash:") || code == "api-error" || code == "bad-response" || code == "http-400" -> CHANGED
        else -> "Something went wrong ($code)."
    }
}
