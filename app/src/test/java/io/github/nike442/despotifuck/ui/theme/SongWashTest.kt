package io.github.nike442.despotifuck.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongWashTest {
    private val grey = 0xFFA9A3B0.toInt()
    private fun lum(c: Int) = SongWash.contrast(c, 0xFF000000.toInt()) // grows with the colour's lightness
    private fun channels(c: Int) = Triple((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)

    @Test
    fun contrast_whiteOnBlack_is21() {
        assertEquals(21.0, SongWash.contrast(0xFFFFFFFF.toInt(), 0xFF000000.toInt()), 0.01)
    }

    @Test
    fun readable_plum_isKept() {
        val plum = 0xFF5A1F33.toInt()
        assertEquals(plum, SongWash.readable(plum))
    }

    @Test
    fun readable_white_isDarkenedUntilGreyTextReads() {
        val c = SongWash.readable(0xFFFFFFFF.toInt())
        assertTrue(SongWash.contrast(c, grey) >= SongWash.MIN_CONTRAST)
    }

    @Test
    fun readable_keepsTheHue() {
        val (r, g, b) = channels(SongWash.readable(0xFFFF2020.toInt()))
        assertTrue("red $r g $g b $b", r > g && r > b)
    }

    @Test
    fun from_noSwatches_isNull() {
        assertNull(SongWash.from(emptyList()))
    }

    @Test
    fun from_greyCover_isReadable() {
        val w = SongWash.from(listOf(0xFFC8C8C8.toInt(), 0xFFB0B0B0.toInt()))!!
        assertTrue(SongWash.contrast(w.top, grey) >= SongWash.MIN_CONTRAST)
        assertTrue(SongWash.contrast(w.mid, grey) >= SongWash.MIN_CONTRAST)
    }

    @Test
    fun from_midIsNeverLighterThanTop() {
        listOf(
            listOf(0xFF102030.toInt(), 0xFFFFFFFF.toInt()),
            listOf(0xFF400010.toInt()),
            listOf(0xFF2E1A47.toInt(), 0xFF5A1F33.toInt()),
        ).forEach { swatches ->
            val w = SongWash.from(swatches)!!
            assertTrue("$swatches", lum(w.mid) <= lum(w.top))
        }
    }

    @Test
    fun coverSeen_newSong_takesItsColours() {
        assertEquals(Wash(1, 2), WashState().coverSeen(Wash(1, 2), inAd = false).wash)
    }

    @Test
    fun coverSeen_duringAd_keepsTheSongsColours() {
        assertEquals(Wash(1, 2), WashState(Wash(1, 2)).coverSeen(Wash(3, 4), inAd = true).wash)
    }

    @Test
    fun coverSeen_noColours_keepsTheLast() {
        assertEquals(Wash(1, 2), WashState(Wash(1, 2)).coverSeen(null, inAd = false).wash)
    }

    @Test
    fun coverSeen_theAdsPictureAfterTheAd_isIgnored() {
        // M6 review: the ad ends before the next song's cover arrives, so the ad's picture is seen once more
        val afterAd = WashState(Wash(1, 2)).coverSeen(Wash(3, 4), inAd = true).coverSeen(Wash(3, 4), inAd = false)
        assertEquals(Wash(1, 2), afterAd.wash)
        assertEquals(Wash(5, 6), afterAd.coverSeen(Wash(5, 6), inAd = false).wash)
    }

    @Test
    fun shown_beforeAnySong_isPlum() {
        assertEquals(Wash(0xFF5A1F33.toInt(), 0xFF2E1A47.toInt()), WashState().shown)
        assertEquals(SongWash.Default, WashState().shown)
    }
}
