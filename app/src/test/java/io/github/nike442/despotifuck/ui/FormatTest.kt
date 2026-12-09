package io.github.nike442.despotifuck.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    @Test
    fun formatDuration_minutesAndHours() {
        assertEquals("3:05", formatDuration(185_000))
        assertEquals("1:02:03", formatDuration(3_723_000))
        assertEquals("0:59", formatDuration(59_999))
    }

    @Test
    fun formatDuration_zeroOrNegative() {
        assertEquals("0:00", formatDuration(0))
        assertEquals("0:00", formatDuration(-5))
    }

    @Test
    fun songCount_singularAndPlural() {
        assertEquals("1 song", songCount(1))
        assertEquals("87 songs", songCount(87))
        assertEquals("0 songs", songCount(0))
    }

    @Test
    fun albumSubtitle_artistsAndYear() {
        assertEquals("Fixture Artist · 2020", albumSubtitle(listOf("Fixture Artist"), 2020))
        assertEquals("A, B", albumSubtitle(listOf("A", "B"), null))
        assertEquals("2021", albumSubtitle(emptyList(), 2021))
    }
}
