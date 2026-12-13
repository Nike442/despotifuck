package io.github.nike442.despotifuck.ui.theme

/** What a panel shows: the plum (Solid look), a blur of what's behind it, or the tint alone (nothing to blur). */
enum class PanelFill { SOLID, BLUR, TINT }

/** [followsLook]: the tab bar and the mini-player follow the Look setting; the Undo message stays frosted (M7 design). */
fun panelFill(look: PanelLook, hasBlurSource: Boolean, followsLook: Boolean): PanelFill = when {
    followsLook && look == PanelLook.SOLID -> PanelFill.SOLID
    hasBlurSource -> PanelFill.BLUR
    else -> PanelFill.TINT
}
