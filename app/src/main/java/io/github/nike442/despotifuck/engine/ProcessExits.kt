package io.github.nike442.despotifuck.engine

import java.time.ZoneId

/**
 * Which parts of the app (the engine runs in several processes: the page, ":media" that plays the sound, ":gpu")
 * Android closed, and why, as log lines. Read from Android's own record (ApplicationExitInfo).
 */
object ProcessExits {
    const val LOW_MEMORY = 3

    data class Exit(val processName: String, val reason: Int, val timeMs: Long)

    private val REASONS = mapOf(
        0 to "unknown", 1 to "exited", 2 to "signal", 3 to "low memory", 4 to "crash", 5 to "native crash",
        6 to "not responding", 7 to "start failed", 8 to "permission change", 9 to "too much resource use",
        10 to "user request", 11 to "user stopped", 12 to "dependency died", 13 to "other", 14 to "freezer",
        15 to "package state change", 16 to "app update",
    )

    /** Android taking a part away: low memory, a crash (Java or native), not responding, too much resource use. */
    private val BREAKDOWNS = setOf(3, 4, 5, 6, 9)

    /** Any other kill signal (Gecko also ends an idle sound part itself) counts only this close before the music broke. */
    const val KILL_BEFORE_BREAK_MS = 5_000L
    private const val SIGNALED = 2

    /**
     * Android closed the engine's sound part (":media", where Gecko decodes and decrypts the music) after [afterMs].
     * The page survives that but can't play again ("Spotify can't play this right now") until it is rebuilt.
     * [musicBrokeAtMs]: when the music stopped without anyone asking, if it did.
     */
    fun soundPartClosed(exits: List<Exit>, packageName: String, afterMs: Long, musicBrokeAtMs: Long? = null): Boolean =
        exits.any {
            it.processName == "$packageName:media" && it.timeMs > afterMs && (
                it.reason in BREAKDOWNS ||
                    (it.reason == SIGNALED && musicBrokeAtMs != null && it.timeMs in (musicBrokeAtMs - KILL_BEFORE_BREAK_MS)..musicBrokeAtMs)
                )
        }

    /** One line per exit after [sinceMs], oldest first. */
    fun lines(exits: List<Exit>, packageName: String, sinceMs: Long, zone: ZoneId = ZoneId.systemDefault()): List<String> =
        exits.filter { it.timeMs > sinceMs }.sortedBy { it.timeMs }.map {
            "diag: Android closed ${part(it.processName, packageName)} (${REASONS[it.reason] ?: "reason ${it.reason}"}) at ${LogTime.clock(it.timeMs, zone)}"
        }

    private fun part(name: String, packageName: String): String {
        val rest = name.removePrefix(packageName).substringBefore("_disable_art_image")
        return if (rest.isEmpty() || name == packageName) "the app" else rest
    }
}
