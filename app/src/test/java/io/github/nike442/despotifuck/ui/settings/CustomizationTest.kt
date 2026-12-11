package io.github.nike442.despotifuck.ui.settings

import io.github.nike442.despotifuck.ui.home.MapKeyValue
import io.github.nike442.despotifuck.ui.nav.Tab
import io.github.nike442.despotifuck.ui.theme.PanelLook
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
}
