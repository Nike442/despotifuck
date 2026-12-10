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
    fun soundPartClosed_lowMemoryAfterThePageStarted() {
        val exits = listOf(
            ProcessExits.Exit("$pkg:media", ProcessExits.LOW_MEMORY, 5_000L), // before this page: already rebuilt
            ProcessExits.Exit("$pkg:sandboxed_tab_disable_art_image_3", ProcessExits.LOW_MEMORY, 22_000L), // the page: handled by Gecko
        )
        assertEquals(false, ProcessExits.soundPartClosed(exits, pkg, afterMs = 10_000L))
        assertEquals(true, ProcessExits.soundPartClosed(exits + ProcessExits.Exit("$pkg:media", ProcessExits.LOW_MEMORY, 15_000L), pkg, afterMs = 10_000L))
        assertEquals(true, ProcessExits.soundPartClosed(listOf(ProcessExits.Exit("$pkg:media", 5, 15_000L)), pkg, afterMs = 10_000L)) // native crash
    }

    @Test
    fun soundPartClosed_otherKill_onlyRightBeforeTheMusicBroke() {
        // Gecko also ends an idle sound part itself (a plain kill signal): that breaks nothing
        val exits = listOf(ProcessExits.Exit("$pkg:media", 2, 15_000L))
        assertEquals(false, ProcessExits.soundPartClosed(exits, pkg, afterMs = 10_000L))
        assertEquals(true, ProcessExits.soundPartClosed(exits, pkg, afterMs = 10_000L, musicBrokeAtMs = 16_000L))
        assertEquals(false, ProcessExits.soundPartClosed(exits, pkg, afterMs = 10_000L, musicBrokeAtMs = 40_000L))
    }

    @Test
    fun soundPartClosed_notWhenItEndedNormally() {
        val exits = listOf(
            ProcessExits.Exit("$pkg:media", 1, 15_000L), // ended by itself
            ProcessExits.Exit("$pkg:media", 16, 16_000L), // app update
            ProcessExits.Exit("$pkg:media", 10, 17_000L), // user request
        )
        assertEquals(false, ProcessExits.soundPartClosed(exits, pkg, afterMs = 10_000L, musicBrokeAtMs = 17_500L))
    }
}
