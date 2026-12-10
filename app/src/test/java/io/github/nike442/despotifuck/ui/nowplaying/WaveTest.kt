package io.github.nike442.despotifuck.ui.nowplaying

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveTest {
    private val w = 1080f
    private val h = 1080f
    private val amp = 38f
    private val xs = (0..24).map { it * w / 24 }

    @Test
    fun scale_wideVideoInSquare_cropsTheSides() {
        val (sx, sy) = VideoCrop.scale(1280, 720, 1000, 1000)
        assertEquals(1280f / 720f, sx, 0.001f)
        assertEquals(1f, sy, 0.001f)
    }

    @Test
    fun scale_tallVideoInSquare_cropsTopAndBottom() {
        val (sx, sy) = VideoCrop.scale(720, 1280, 1000, 1000)
        assertEquals(1f, sx, 0.001f)
        assertEquals(1280f / 720f, sy, 0.001f)
    }

    @Test
    fun scale_sameShape_isOne() {
        assertEquals(1f to 1f, VideoCrop.scale(500, 500, 1000, 1000))
        assertEquals(1f to 1f, VideoCrop.scale(0, 0, 1000, 1000)) // size not known yet
    }

    @Test
    fun y_atStart_isBelowTheBottom() {
        xs.forEach { x -> assertTrue("x=$x", WaveEdge.y(x, w, h, 0f, amp) >= h) }
    }

    @Test
    fun y_atEnd_isAboveTheTop() {
        xs.forEach { x -> assertTrue("x=$x", WaveEdge.y(x, w, h, 1f, amp) <= 0f) }
    }

    @Test
    fun y_isWavy() {
        val wavelength = w * 2 / 3
        val ys = listOf(0f, wavelength / 4, wavelength / 2, wavelength * 3 / 4).map { WaveEdge.y(it, w, h, 0.5f, amp) }
        assertTrue(ys.toString(), ys.max() - ys.min() > amp)
    }

    @Test
    fun y_rises() {
        assertTrue(WaveEdge.y(100f, w, h, 0.3f, amp) > WaveEdge.y(100f, w, h, 0.6f, amp))
    }
}
