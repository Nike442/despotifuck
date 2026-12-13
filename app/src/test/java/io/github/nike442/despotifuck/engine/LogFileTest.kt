package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LogFileTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun text(name: String) = File(tmp.root, name).readText()

    @Test
    fun append_writesOneLineEach() {
        val log = LogFile(tmp.root)
        log.append("a")
        log.append("b")
        assertEquals("a\nb\n", text(LogFile.NAME))
    }

    @Test
    fun append_keepsWhatAnEarlierRunWrote() {
        // the app was closed (swiped away) and opened again: the old lines are still there
        LogFile(tmp.root).append("before")
        LogFile(tmp.root).append("after")
        assertEquals("before\nafter\n", text(LogFile.NAME))
    }

    @Test
    fun append_pastTheLimit_startsAFreshFileAndKeepsThePreviousOne() {
        val log = LogFile(tmp.root, maxBytes = 10)
        log.append("12345678")
        log.append("abcdef")
        assertEquals("12345678\n", text(LogFile.OLD_NAME))
        assertEquals("abcdef\n", text(LogFile.NAME))
    }

    @Test
    fun append_pastTheLimitAgain_replacesThePreviousFile() {
        val log = LogFile(tmp.root, maxBytes = 10)
        log.append("12345678")
        log.append("abcdef")
        log.append("ghijk")
        assertEquals("abcdef\n", text(LogFile.OLD_NAME))
        assertEquals("ghijk\n", text(LogFile.NAME))
    }

    @Test
    fun append_withinTheLimit_hasNoPreviousFile() {
        LogFile(tmp.root, maxBytes = 100).append("short")
        assertTrue(File(tmp.root, LogFile.NAME).exists())
        assertFalse(File(tmp.root, LogFile.OLD_NAME).exists())
    }
}
