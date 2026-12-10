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

    /** Ends that aren't a breakdown: it ended by itself, the user stopped it, an app update. */
    private val NORMAL_ENDS = setOf(1, 10, 11, 15, 16)

    /**
     * The engine's sound part (":media", where Gecko decodes and decrypts the music) broke down after [sinceMs]. If
     * the page was using it, the page can't play again ("Spotify can't play this right now") until it is rebuilt.
     * An unused sound part can go too without harm, so the caller asks only once the music failed: [sinceMs] is a few
     * seconds before the music stopped by itself, or when the page started for a ▶ that didn't start it.
     */
    fun soundPartClosed(exits: List<Exit>, packageName: String, sinceMs: Long): Boolean =
        exits.any { it.processName == "$packageName:media" && it.timeMs > sinceMs && it.reason !in NORMAL_ENDS }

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
