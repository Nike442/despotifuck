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

    /** Discovery: save the raw answer of a GET to api.spotify.com or "spclient:/…" (the extension refuses others). */
    data class ProbeGet(val name: String, val url: String) : DebugCommand

    /** POST [bodyJson] to [address] (one of the extension's allowed read-only addresses); dumped as <name>.response. */
    data class ProbePost(val name: String, val address: String, val bodyJson: String) : DebugCommand

    companion object {
        fun parse(extra: String?): DebugCommand? = when (extra) {
            "trace-api" -> TraceApi(180)
            "clear-dumps" -> ClearDumps
            "selftest" -> SelfTest
            "play-test" -> PlayTest
            else -> parseProbePost(extra) ?: parseProbeGet(extra) ?: parseProbe(extra)
        }

        private val PROBE_NAME = Regex("[A-Za-z0-9_-]{1,40}")

        /** "probe-post <name> <address> <json>" */
        private fun parseProbePost(extra: String?): ProbePost? {
            if (extra == null || !extra.startsWith("probe-post ")) return null
            val parts = extra.removePrefix("probe-post ").trim().split(Regex("\\s+"), limit = 3)
            if (parts.size != 3 || !parts[0].matches(PROBE_NAME)) return null
            if (runCatching { org.json.JSONObject(parts[2]) }.isFailure) return null
            return ProbePost(parts[0], parts[1], parts[2])
        }

        /** "probe-get <name> <url>" */
        private fun parseProbeGet(extra: String?): ProbeGet? {
            if (extra == null || !extra.startsWith("probe-get ")) return null
            val parts = extra.removePrefix("probe-get ").trim().split(Regex("\\s+"))
            if (parts.size != 2 || !parts[0].matches(PROBE_NAME)) return null
            return ProbeGet(parts[0], parts[1])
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
