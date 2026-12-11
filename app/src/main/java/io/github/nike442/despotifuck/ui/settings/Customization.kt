package io.github.nike442.despotifuck.ui.settings

import io.github.nike442.despotifuck.ui.home.KeyValue
import io.github.nike442.despotifuck.ui.nav.Tab
import io.github.nike442.despotifuck.ui.theme.Gradients
import io.github.nike442.despotifuck.ui.theme.PanelLook
import io.github.nike442.despotifuck.ui.theme.SongWash
import io.github.nike442.despotifuck.ui.theme.Wash
import io.github.nike442.despotifuck.ui.theme.WashState

/**
 * Niko's customization (M7): the bars' look, the background, the tab order and the two sound rules. The defaults
 * are the app as it was before M7. Log out keeps it: these are the app's settings, not the account's.
 */
data class Customization(
    val look: PanelLook = PanelLook.FROSTED,
    val songColours: Boolean = true,
    val gradient: String = "plum",
    val customTop: Int = SongWash.Default.top,
    val customMid: Int = SongWash.Default.mid,
    val tabs: List<Tab> = Tab.entries,
    val pauseAtZero: Boolean = true,
    val pauseOnDisconnect: Boolean = true,
)

/** [Customization.gradient] when Niko's own two colours are chosen. */
const val CUSTOM_GRADIENT = "custom"

/**
 * The background's colours: the song's (M6) while that switch is on; otherwise the chosen ready-made gradient, or
 * Niko's own colours darkened just as far as the grey text needs (an unknown gradient shows plum).
 */
fun backgroundWash(c: Customization, song: WashState): Wash = when {
    c.songColours -> song.shown
    c.gradient == CUSTOM_GRADIENT -> customWash(c)
    else -> Gradients.byId(c.gradient)?.wash ?: SongWash.Default
}

/** Niko's own two colours, made readable. */
fun customWash(c: Customization): Wash = SongWash.from(listOf(c.customTop, c.customMid)) ?: SongWash.Default

/** [tab] moved one place up (by −1) or down (by +1); past either end, unchanged. */
fun Customization.moveTab(tab: Tab, by: Int): Customization {
    val from = tabs.indexOf(tab)
    val to = from + by
    if (from < 0 || to !in tabs.indices) return this
    val moved = tabs.toMutableList()
    moved[from] = moved[to]
    moved[to] = tab
    return copy(tabs = moved)
}

/** Keeps [Customization] (prefs file [FILE]), one key per setting: a broken or missing one falls back alone. */
class CustomizationStore(private val kv: KeyValue) {
    fun load(): Customization {
        val d = Customization()
        return Customization(
            look = kv.get(LOOK)?.let { v -> PanelLook.entries.firstOrNull { it.name == v } } ?: d.look,
            songColours = bool(SONG_COLOURS) ?: d.songColours,
            gradient = kv.get(GRADIENT)?.takeIf { it.isNotBlank() } ?: d.gradient,
            customTop = colour(CUSTOM_TOP) ?: d.customTop,
            customMid = colour(CUSTOM_MID) ?: d.customMid,
            tabs = tabs() ?: d.tabs,
            pauseAtZero = bool(PAUSE_AT_ZERO) ?: d.pauseAtZero,
            pauseOnDisconnect = bool(PAUSE_ON_DISCONNECT) ?: d.pauseOnDisconnect,
        )
    }

    fun save(c: Customization) {
        kv.put(LOOK, c.look.name)
        kv.put(SONG_COLOURS, c.songColours.toString())
        kv.put(GRADIENT, c.gradient)
        kv.put(CUSTOM_TOP, c.customTop.toString())
        kv.put(CUSTOM_MID, c.customMid.toString())
        kv.put(TABS, c.tabs.joinToString(",") { it.name })
        kv.put(PAUSE_AT_ZERO, c.pauseAtZero.toString())
        kv.put(PAUSE_ON_DISCONNECT, c.pauseOnDisconnect.toString())
    }

    private fun bool(key: String): Boolean? = kv.get(key)?.toBooleanStrictOrNull()

    private fun colour(key: String): Int? = kv.get(key)?.toIntOrNull()

    /** Valid only as an order of all the tabs, each once. */
    private fun tabs(): List<Tab>? {
        val names = kv.get(TABS)?.split(",") ?: return null
        val tabs = names.map { n -> Tab.entries.firstOrNull { it.name == n } ?: return null }
        return tabs.takeIf { it.size == Tab.entries.size && it.toSet() == Tab.entries.toSet() }
    }

    companion object {
        const val FILE = "dsf-settings"
        private const val LOOK = "look"
        private const val SONG_COLOURS = "songColours"
        private const val GRADIENT = "gradient"
        private const val CUSTOM_TOP = "customTop"
        private const val CUSTOM_MID = "customMid"
        private const val TABS = "tabs"
        private const val PAUSE_AT_ZERO = "pauseAtZero"
        private const val PAUSE_ON_DISCONNECT = "pauseOnDisconnect"
    }
}
