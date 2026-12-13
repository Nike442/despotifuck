package io.github.nike442.despotifuck.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class PanelFillTest {
    @Test
    fun solid_makesTheBarsSolid() {
        assertEquals(PanelFill.SOLID, panelFill(PanelLook.SOLID, hasBlurSource = true, followsLook = true))
    }

    @Test
    fun solid_leavesTheUndoMessageFrosted() {
        // 2026-12-13: the Look setting is for the tab bar and the mini-player only (M7 design)
        assertEquals(PanelFill.BLUR, panelFill(PanelLook.SOLID, hasBlurSource = true, followsLook = false))
    }

    @Test
    fun frosted_blursWhatIsBehind() {
        assertEquals(PanelFill.BLUR, panelFill(PanelLook.FROSTED, hasBlurSource = true, followsLook = true))
    }

    @Test
    fun nothingToBlur_isTheTint() {
        assertEquals(PanelFill.TINT, panelFill(PanelLook.FROSTED, hasBlurSource = false, followsLook = true))
        assertEquals(PanelFill.TINT, panelFill(PanelLook.SOLID, hasBlurSource = false, followsLook = false))
    }
}
