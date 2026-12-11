package io.github.nike442.despotifuck.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class HsvTest {
    @Test
    fun toArgb_primaries() {
        assertEquals(0xFFFF0000.toInt(), Hsv.toArgb(0f, 1f, 1f))
        assertEquals(0xFF00FF00.toInt(), Hsv.toArgb(120f, 1f, 1f))
        assertEquals(0xFF0000FF.toInt(), Hsv.toArgb(240f, 1f, 1f))
        assertEquals(0xFFFFFFFF.toInt(), Hsv.toArgb(200f, 0f, 1f))
        assertEquals(0xFF000000.toInt(), Hsv.toArgb(200f, 0.7f, 0f))
    }

    @Test
    fun of_roundTrips() {
        listOf(0xFF5A1F33.toInt(), 0xFF1ED760.toInt(), 0xFF808080.toInt(), 0xFF2E1A47.toInt()).forEach { c ->
            val (h, s, v) = Hsv.of(c)
            assertEquals(Integer.toHexString(c), c, Hsv.toArgb(h, s, v))
        }
    }

    @Test
    fun of_red_isHueZeroFull() {
        val (h, s, v) = Hsv.of(0xFFFF0000.toInt())
        assertEquals(0f, h, 0.01f)
        assertEquals(1f, s, 0.001f)
        assertEquals(1f, v, 0.001f)
    }
}
