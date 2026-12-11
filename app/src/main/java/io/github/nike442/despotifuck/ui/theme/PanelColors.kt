package io.github.nike442.despotifuck.ui.theme

/**
 * The frosted panels' colours (tab bar, mini-player) as ARGB ints, pure so the tests can check them: over the blur
 * of a white cover, the panel's text must still read (≥ 4.5:1; M6 review).
 */
object PanelColors {
    /** The tint over the blur: 80% of the app's dark plum. */
    const val TINT = 0xCC1E1622.toInt()

    /** M7 "Solid": the same plum as the tint, not see-through. */
    const val SOLID = 0xFF1E1622.toInt()

    /** Grey text and icons on a panel (lighter than the screens' grey, which sits on solid dark). */
    const val SECONDARY = 0xFFD0CAD6.toInt()

    /** The selected tab (a lighter shade of the accent blue). */
    const val SELECTED = 0xFF9DBEFF.toInt()

    /** [top] (with its alpha) laid over the opaque [bottom]. */
    fun over(top: Int, bottom: Int): Int {
        val a = ((top ushr 24) and 0xFF) / 255.0
        fun ch(shift: Int): Int {
            val t = (top shr shift) and 0xFF
            val b = (bottom shr shift) and 0xFF
            return Math.round(a * t + (1 - a) * b).toInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }
}
