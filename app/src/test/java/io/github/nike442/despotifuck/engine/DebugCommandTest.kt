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
}
