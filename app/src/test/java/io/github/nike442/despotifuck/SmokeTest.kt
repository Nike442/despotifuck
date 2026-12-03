package io.github.nike442.despotifuck

import org.junit.Assert.assertEquals
import org.junit.Test

class SmokeTest {
    @Test
    fun appLabel_isExact() {
        assertEquals("DeSpotiFUCK", AppInfo.LABEL)
    }
}
