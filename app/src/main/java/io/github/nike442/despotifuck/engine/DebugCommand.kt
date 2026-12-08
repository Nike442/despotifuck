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

    /** Plays the first playlist from its 3rd song (starts music: only with Niko's OK). */
    data object PlayTest : DebugCommand

    /** Discovery: save the raw answer of one read-only GraphQL query (the extension refuses anything else). */
    data class Probe(val op: String, val variablesJson: String) : DebugCommand

    companion object {
        fun parse(extra: String?): DebugCommand? = when (extra) {
            "trace-api" -> TraceApi(180)
            "clear-dumps" -> ClearDumps
            "selftest" -> SelfTest
            "play-test" -> PlayTest
            else -> parseProbe(extra)
        }

        /** "probe <operation> [<variables as JSON>]" */
        private fun parseProbe(extra: String?): Probe? {
            if (extra == null || !(extra == "probe" || extra.startsWith("probe "))) return null
            val rest = extra.removePrefix("probe").trim()
            if (rest.isEmpty()) return null
            val op = rest.substringBefore(' ')
            return Probe(op, rest.substringAfter(' ', "").trim().ifEmpty { "{}" })
        }
    }
}
