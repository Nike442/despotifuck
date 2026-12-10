package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DebugCommandTest {
    @Test
    fun traceApi_recordsForThreeMinutes() {
        assertEquals(DebugCommand.TraceApi(180), DebugCommand.parse("trace-api"))
    }

    @Test
    fun clearDumps() {
        assertEquals(DebugCommand.ClearDumps, DebugCommand.parse("clear-dumps"))
    }

    @Test
    fun selfTest() {
        assertEquals(DebugCommand.SelfTest, DebugCommand.parse("selftest"))
    }

    @Test
    fun unknownOrMissing_isNull() {
        listOf(null, "", "rm -rf").forEach { assertNull(it, DebugCommand.parse(it)) }
    }

    @Test
    fun probe_takesOperationAndVariables() {
        assertEquals(
            DebugCommand.Probe("fetchPlaylist", """{"uri":"spotify:playlist:x","limit":5}"""),
            DebugCommand.parse("""probe fetchPlaylist {"uri":"spotify:playlist:x","limit":5}"""),
        )
    }

    @Test
    fun probe_withoutVariables_usesEmptyObject() {
        assertEquals(DebugCommand.Probe("profileAttributes", "{}"), DebugCommand.parse("probe profileAttributes"))
    }

    @Test
    fun probe_withoutOperation_isNull() {
        assertNull(DebugCommand.parse("probe"))
        assertNull(DebugCommand.parse("probe "))
    }

    @Test
    fun playTest() {
        assertEquals(DebugCommand.PlayTest, DebugCommand.parse("play-test"))
    }

    @Test
    fun parse_probeGet() {
        assertEquals(
            DebugCommand.ProbeGet("player", "https://api.spotify.com/v1/me/player"),
            DebugCommand.parse("probe-get player https://api.spotify.com/v1/me/player"),
        )
    }

    @Test
    fun parse_probeGet_badName_isNull() {
        assertNull(DebugCommand.parse("probe-get a/b https://api.spotify.com/v1/me"))
        assertNull(DebugCommand.parse("probe-get " + "a".repeat(41) + " https://api.spotify.com/v1/me"))
    }

    @Test
    fun parse_probeGet_missingUrl_isNull() {
        assertNull(DebugCommand.parse("probe-get player"))
        assertNull(DebugCommand.parse("probe-get"))
    }
}
