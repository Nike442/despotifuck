package io.github.nike442.despotifuck.engine

/**
 * Developer commands, sent over adb:
 * `adb shell am start -n io.github.nike442.despotifuck/.MainActivity --es dsf_debug <name>`.
 */
sealed interface DebugCommand {
    /** Record which Spotify API calls the web player makes, and save their answers (see DumpWriter). */
    data class TraceApi(val seconds: Int) : DebugCommand

    data object ClearDumps : DebugCommand

    /** Read-only bridge check; logs counts and timings only. */
    data object SelfTest : DebugCommand

    companion object {
        fun parse(extra: String?): DebugCommand? = when (extra) {
            "trace-api" -> TraceApi(180)
            "clear-dumps" -> ClearDumps
            "selftest" -> SelfTest
            else -> null
        }
    }
}
