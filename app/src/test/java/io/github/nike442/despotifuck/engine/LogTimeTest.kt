package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class LogTimeTest {
    private val utc = ZoneId.of("UTC")

    @Test
    fun stamp_putsTheLocalTimeFirst() {
        assertEquals("00:00:05 now playing", LogTime.stamp("now playing", 5_000L, utc))
        assertEquals("13:07:09 x", LogTime.stamp("x", (13 * 3600 + 7 * 60 + 9) * 1_000L, utc))
    }

    @Test
    fun fileStamp_hasTheDateAndMilliseconds() {
        // the log file spans days and app restarts
        assertEquals("01-01 00:00:01.250 x", LogTime.fileStamp("x", 1_250L, ZoneId.of("UTC")))
    }
}
