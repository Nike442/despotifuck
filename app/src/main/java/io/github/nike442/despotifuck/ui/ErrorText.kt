package io.github.nike442.despotifuck.ui

/** A bridge error code (see SpotifyCalls / calls.js) in plain words. Codes never show: they're in the Debug log. */
object ErrorText {
    private const val CHANGED = "Spotify changed something. Open Settings → Debug and copy the log."
    private val CHANGED_CODES = setOf("api-error", "bad-response", "http-400", "bad-args", "unknown-fn", "not-a-query", "no-player")

    fun of(code: String): String {
        val http = code.removePrefix("http-").takeIf { code.startsWith("http-") }?.toIntOrNull()
        return when {
            code == "no-session" || code == "no-bridge" -> "Spotify is still starting…"
            code == "no-device" -> "The player is still loading. Try again in a few seconds."
            code == "timeout" -> "Spotify didn't answer. Try again."
            code == "network" -> "No internet connection. Check Wi-Fi or mobile data, then try again."
            http == 401 -> "Spotify session expired. Try again."
            http == 403 || code == "not-allowed" -> "Spotify didn't allow that."
            http == 404 || code == "not-found" -> "Spotify couldn't find this. It may have been removed."
            http == 429 -> "Spotify is busy. Wait a minute and try again."
            http != null && http in 500..599 -> "Spotify is having trouble right now. Try again later."
            code.startsWith("no-hash:") || code in CHANGED_CODES -> CHANGED
            else -> "Something went wrong. Try again."
        }
    }

    /**
     * For a failed play: Spotify answers 404 or 410 when the web player isn't the active player, even after the
     * extension's transfer (2026-12-15). The song itself is fine.
     */
    fun ofPlay(code: String): String =
        if (code == "http-404" || code == "http-410") "Spotify's player isn't ready. Try again in a moment." else of(code)
}
