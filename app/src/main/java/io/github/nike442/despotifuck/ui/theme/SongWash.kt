package io.github.nike442.despotifuck.ui.theme

import kotlin.math.pow

/** The two colours of the wash behind the top of the screens, as ARGB ints (pure, so the tests run on the JVM). */
data class Wash(val top: Int, val mid: Int)

/**
 * The wash takes its colours from the playing song's cover (M6), darkened only as far as the grey text over it
 * needs to stay readable (WCAG contrast ≥ [MIN_CONTRAST] with #A9A3B0). Darkening scales the three channels
 * together, so a colour keeps its hue.
 */
object SongWash {
    val Default = Wash(0xFF5A1F33.toInt(), 0xFF2E1A47.toInt())
    const val MIN_CONTRAST = 4.5
    private const val GREY_TEXT = 0xFFA9A3B0.toInt()
    private const val MID_SHADE = 0.6

    private fun linear(channel: Int): Double {
        val s = channel / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(c: Int): Double =
        0.2126 * linear((c shr 16) and 0xFF) + 0.7152 * linear((c shr 8) and 0xFF) + 0.0722 * linear(c and 0xFF)

    /** WCAG contrast ratio of two colours, 1…21. */
    fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun shade(c: Int, factor: Double): Int {
        fun ch(shift: Int) = (((c shr shift) and 0xFF) * factor).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    private fun darkenUntil(c: Int, ok: (Int) -> Boolean): Int {
        if (ok(c)) return c
        var factor = 1.0
        while (factor > 0.02) {
            factor *= 0.95
            val next = shade(c, factor)
            if (ok(next)) return next
        }
        return 0xFF000000.toInt()
    }

    /** [c] darkened just enough for the grey text to read over it; a colour already dark enough is kept as is. */
    fun readable(c: Int): Int = darkenUntil(c or (0xFF shl 24)) { contrast(it, GREY_TEXT) >= MIN_CONTRAST }

    /** The wash for a cover's swatches (most telling first), or null when there are none. */
    fun from(swatches: List<Int>): Wash? {
        val first = swatches.firstOrNull() ?: return null
        val top = readable(first)
        val second = readable(swatches.getOrNull(1) ?: shade(first, MID_SHADE))
        val topLum = luminance(top)
        return Wash(top, darkenUntil(second) { luminance(it) <= topLum })
    }
}

/**
 * The wash being shown: a new song's cover changes it; ads and covers without colours leave it as it was. The ad's
 * picture is remembered, because the ad ends before the next song's cover arrives and it is seen once more then.
 */
data class WashState(val wash: Wash? = null, val adColours: Wash? = null) {
    fun coverSeen(colors: Wash?, inAd: Boolean): WashState = when {
        colors == null -> this
        inAd -> copy(adColours = colors)
        colors == adColours -> this
        else -> copy(wash = colors, adColours = null)
    }

    val shown: Wash get() = wash ?: SongWash.Default
}
