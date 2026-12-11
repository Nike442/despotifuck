package io.github.nike442.despotifuck.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelColorsTest {
    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()

    @Test
    fun over_opaqueTop_isTheTop() {
        assertEquals(0xFF102030.toInt(), PanelColors.over(0xFF102030.toInt(), white))
    }

    @Test
    fun over_clearTop_isTheBottom() {
        assertEquals(white, PanelColors.over(0x00102030, white))
    }

    @Test
    fun panelText_readsOverAWhiteCover() {
        // M6 review: the tab bar and mini-player over a white cover's blur
        val behind = PanelColors.over(PanelColors.TINT, white)
        listOf(white, PanelColors.SECONDARY, PanelColors.SELECTED).forEach {
            assertTrue(Integer.toHexString(it), SongWash.contrast(it, behind) >= SongWash.MIN_CONTRAST)
        }
    }

    @Test
    fun panelText_readsOverADarkCover() {
        val behind = PanelColors.over(PanelColors.TINT, black)
        listOf(white, PanelColors.SECONDARY, PanelColors.SELECTED).forEach {
            assertTrue(Integer.toHexString(it), SongWash.contrast(it, behind) >= SongWash.MIN_CONTRAST)
        }
    }

    @Test
    fun panelText_readsOverSolid() {
        // M7: the Solid look is the same plum, not see-through
        assertEquals(0xFF, (PanelColors.SOLID ushr 24) and 0xFF)
        listOf(white, PanelColors.SECONDARY, PanelColors.SELECTED).forEach {
            assertTrue(Integer.toHexString(it), SongWash.contrast(it, PanelColors.SOLID) >= SongWash.MIN_CONTRAST)
        }
    }
}
