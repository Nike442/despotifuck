package io.github.nike442.despotifuck.ui.settings

import io.github.nike442.despotifuck.ui.home.MapKeyValue
import io.github.nike442.despotifuck.ui.nav.Tab
import io.github.nike442.despotifuck.ui.theme.Gradients
import io.github.nike442.despotifuck.ui.theme.PanelLook
import io.github.nike442.despotifuck.ui.theme.SongWash
import io.github.nike442.despotifuck.ui.theme.Wash
import io.github.nike442.despotifuck.ui.theme.WashState
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class CustomizationTest {
    @Test
    fun load_nothingSaved_isDefaults() {
        assertEquals(Customization(), CustomizationStore(MapKeyValue()).load())
    }

    @Test
    fun defaults_areTodaysApp() {
        val c = Customization()
        assertEquals(PanelLook.FROSTED, c.look)
        assertEquals(true, c.songColours)
        assertEquals("plum", c.gradient)
        assertEquals(listOf(Tab.HOME, Tab.SEARCH, Tab.LIBRARY, Tab.SETTINGS), c.tabs)
        assertEquals(true, c.pauseAtZero)
        assertEquals(true, c.pauseOnDisconnect)
    }

    @Test
    fun saveThenLoad_keepsEverything() {
        val kv = MapKeyValue()
        val c = Customization(
            look = PanelLook.SOLID,
            songColours = false,
            gradient = "ocean",
            customTop = 0xFF123456.toInt(),
            customMid = 0xFF0A0B0C.toInt(),
            tabs = listOf(Tab.SETTINGS, Tab.HOME, Tab.SEARCH, Tab.LIBRARY),
            pauseAtZero = false,
            pauseOnDisconnect = false,
        )
        CustomizationStore(kv).save(c)
        assertEquals(c, CustomizationStore(kv).load())
    }

    @Test
    fun load_brokenValue_fallsBackForThatSettingOnly() {
        val kv = MapKeyValue()
        kv.put("look", "WOBBLY")
        kv.put("tabs", "HOME,HOME,SEARCH,LIBRARY")
        kv.put("customTop", "x")
        kv.put("songColours", "maybe")
        kv.put("pauseAtZero", "false")
        assertEquals(Customization(pauseAtZero = false), CustomizationStore(kv).load())
    }

    @Test
    fun load_tabsMissingOne_fallsBack() {
        val kv = MapKeyValue()
        kv.put("tabs", "SEARCH,HOME,LIBRARY")
        assertEquals(Customization().tabs, CustomizationStore(kv).load().tabs)
    }

    @Test
    fun moveTab_up_swapsWithTheOneAbove() {
        assertEquals(
            listOf(Tab.SEARCH, Tab.HOME, Tab.LIBRARY, Tab.SETTINGS),
            Customization().moveTab(Tab.SEARCH, -1).tabs,
        )
    }

    @Test
    fun moveTab_down_swapsWithTheOneBelow() {
        assertEquals(
            listOf(Tab.SEARCH, Tab.HOME, Tab.LIBRARY, Tab.SETTINGS),
            Customization().moveTab(Tab.HOME, +1).tabs,
        )
    }

    @Test
    fun moveTab_pastTheEnds_changesNothing() {
        assertEquals(Customization(), Customization().moveTab(Tab.HOME, -1))
        assertEquals(Customization(), Customization().moveTab(Tab.SETTINGS, +1))
    }

    private val songs = WashState(wash = Wash(0xFF203040.toInt(), 0xFF101820.toInt()))
    private val black = 0xFF000000.toInt()

    @Test
    fun backgroundWash_songColoursOn_isTheSongs() {
        assertEquals(songs.shown, backgroundWash(Customization(), songs))
        assertEquals(SongWash.Default, backgroundWash(Customization(), WashState()))
    }

    @Test
    fun backgroundWash_off_isThePreset() {
        val p = Gradients.presets[1]
        assertEquals(p.wash, backgroundWash(Customization(songColours = false, gradient = p.id), songs))
    }

    @Test
    fun backgroundWash_unknownPreset_isPlum() {
        assertEquals(SongWash.Default, backgroundWash(Customization(songColours = false, gradient = "gone"), songs))
    }

    @Test
    fun backgroundWash_customWhite_isReadable() {
        val white = 0xFFFFFFFF.toInt()
        val c = Customization(songColours = false, gradient = "custom", customTop = white, customMid = white)
        val w = backgroundWash(c, songs)
        assertTrue(SongWash.contrast(w.top, 0xFFA9A3B0.toInt()) >= SongWash.MIN_CONTRAST)
        assertTrue(SongWash.contrast(w.mid, black) <= SongWash.contrast(w.top, black))
    }

    @Test
    fun backgroundWash_custom_isThePickedColoursWhenDarkEnough() {
        val c = Customization(songColours = false, gradient = "custom", customTop = 0xFF203040.toInt(), customMid = 0xFF101820.toInt())
        assertEquals(Wash(0xFF203040.toInt(), 0xFF101820.toInt()), backgroundWash(c, WashState()))
    }

    @Test
    fun backgroundWash_keepsTheGradientWhenSwitchedBackOn() {
        val p = Gradients.presets[1]
        val off = Customization(songColours = false, gradient = p.id)
        val on = off.copy(songColours = true)
        assertEquals(songs.shown, backgroundWash(on, songs))
        assertEquals(p.wash, backgroundWash(on.copy(songColours = false), songs))
    }
}
