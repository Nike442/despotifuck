package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class ProcessExitsTest {
    private val pkg = "io.github.nike442.despotifuck"
    private val utc = ZoneId.of("UTC")

    @Test
    fun lines_newExitsOnly_oldestFirst() {
        val exits = listOf(
            ProcessExits.Exit("$pkg:media", ProcessExits.LOW_MEMORY, 20_000L),
            ProcessExits.Exit("$pkg:gpu_disable_art_image_", ProcessExits.LOW_MEMORY, 15_000L),
            ProcessExits.Exit(pkg, 10, 5_000L), // seen at the last look
        )
        assertEquals(
            listOf(
                "diag: Android closed :gpu (low memory) at 00:00:15",
                "diag: Android closed :media (low memory) at 00:00:20",
            ),
            ProcessExits.lines(exits, pkg, sinceMs = 10_000L, zone = utc),
        )
    }

    @Test
    fun lines_namesTheEnginePartAndReason() {
        val exits = listOf(
            ProcessExits.Exit("$pkg:sandboxed_tab_disable_art_image_11", 4, 1_000L),
            ProcessExits.Exit(pkg, 10, 2_000L),
            ProcessExits.Exit("$pkg:media", 99, 3_000L),
        )
        assertEquals(
            listOf(
                "diag: Android closed :sandboxed_tab (crash) at 00:00:01",
                "diag: Android closed the app (user request) at 00:00:02",
                "diag: Android closed :media (reason 99) at 00:00:03",
            ),
            ProcessExits.lines(exits, pkg, sinceMs = 0L, zone = utc),
        )
    }

    @Test
    fun soundPartClosed_anyBreakdownSinceTheTime() {
        // the caller picks the time: a few seconds before the music broke, or when the page started
        val exits = listOf(
            ProcessExits.Exit("$pkg:media", ProcessExits.LOW_MEMORY, 5_000L), // earlier
            ProcessExits.Exit("$pkg:sandboxed_tab_disable_art_image_3", ProcessExits.LOW_MEMORY, 22_000L), // the page: Gecko's
        )
        assertEquals(false, ProcessExits.soundPartClosed(exits, pkg, sinceMs = 10_000L))
        for (reason in listOf(ProcessExits.LOW_MEMORY, 2, 5)) { // low memory, a kill signal, a native crash
            assertEquals(true, ProcessExits.soundPartClosed(exits + ProcessExits.Exit("$pkg:media", reason, 15_000L), pkg, sinceMs = 10_000L))
        }
    }

    @Test
    fun soundPartClosed_notWhenItEndedNormally() {
        val exits = listOf(
            ProcessExits.Exit("$pkg:media", 1, 15_000L), // ended by itself
            ProcessExits.Exit("$pkg:media", 16, 16_000L), // app update
            ProcessExits.Exit("$pkg:media", 10, 17_000L), // user request
        )
        assertEquals(false, ProcessExits.soundPartClosed(exits, pkg, sinceMs = 10_000L))
    }
}
