package io.github.nike442.despotifuck.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LrcTest {
    @Test
    fun parse_timedLines() {
        assertEquals(
            LyricsText(true, listOf(LyricLine(1000, "a"), LyricLine(4500, "b"))),
            Lrc.parse("[00:01.00]a\n[00:04.50] b \r\n"),
        )
    }

    @Test
    fun parse_twoTimesOnOneLine_givesTwoLinesInOrder() {
        assertEquals(
            listOf(LyricLine(1000, "chorus"), LyricLine(2000, "x"), LyricLine(9000, "chorus")),
            Lrc.parse("[00:01.00][00:09.00]chorus\n[00:02.00]x")!!.lines,
        )
    }

    @Test
    fun parse_timeForms() {
        assertEquals(
            listOf(1230L, 1234L, 1500L, 62000L),
            Lrc.parse("[00:01.23]b\n[00:01.234]a\n[00:01.5]h\n[01:02]c")!!.lines.map { it.startMs },
        )
    }

    @Test
    fun parse_skipsTags() {
        assertEquals(LyricsText(true, listOf(LyricLine(1000, "a"))), Lrc.parse("[ar:x]\n[offset:+500]\n[00:01.00]a"))
    }

    @Test
    fun parse_keepsEmptyTimedLinesAsGaps() {
        assertEquals(
            listOf(LyricLine(1000, "a"), LyricLine(3000, ""), LyricLine(5000, "b")),
            Lrc.parse("[00:01.00]a\n[00:03.00]\n[00:05.00]b")!!.lines,
        )
    }

    @Test
    fun parse_sortsByTime() {
        assertEquals(listOf(LyricLine(1000, "a"), LyricLine(5000, "b")), Lrc.parse("[00:05.00]b\n[00:01.00]a")!!.lines)
    }

    @Test
    fun parse_plainText_isUnsynced() {
        assertEquals(
            LyricsText(false, listOf(LyricLine(null, "line one"), LyricLine(null, ""), LyricLine(null, "line two"))),
            Lrc.parse("\n[ar:x]\nline one\n\n line two\n\n"),
        )
    }

    @Test
    fun parse_blank_isNull() {
        assertNull(Lrc.parse(""))
        assertNull(Lrc.parse("  \n \n"))
        assertNull(Lrc.parse("[ar:x]\n[ti:y]"))
    }
}
