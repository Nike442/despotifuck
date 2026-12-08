package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class DumpWriterTest {
    @Test
    fun safeName_keepsPlainNames() {
        assertEquals("fetchPlaylist", DumpWriter.safeName("fetchPlaylist"))
        assertEquals("fetchPlaylist.request", DumpWriter.safeName("fetchPlaylist.request"))
    }

    @Test
    fun safeName_cannotLeaveTheFolder() {
        assertEquals("a_b", DumpWriter.safeName("../a b"))
    }

    @Test
    fun safeName_emptyBecomesDump() {
        assertEquals("dump", DumpWriter.safeName(""))
        assertEquals("dump", DumpWriter.safeName("..."))
    }

    @Test
    fun safeName_isCutTo60Chars() {
        assertEquals(60, DumpWriter.safeName("x".repeat(80)).length)
    }
}
