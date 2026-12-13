package io.github.nike442.despotifuck.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageMemoryTest {
    @Test
    fun keepsWhatWasPut() {
        val m = PageMemory<String, Int>()
        m.put("spotify:artist:a", 1)
        assertEquals(1, m["spotify:artist:a"])
        assertNull(m["spotify:artist:b"])
    }

    @Test
    fun keepOnly_forgetsPagesNoLongerOpen() {
        // 2026-12-13: an artist page reloaded on Back from its album; it is kept while Back can reach it
        val m = PageMemory<String, Int>()
        m.put("a", 1)
        m.put("b", 2)
        m.keepOnly(setOf("b"))
        assertNull(m["a"])
        assertEquals(2, m["b"])
    }
}
