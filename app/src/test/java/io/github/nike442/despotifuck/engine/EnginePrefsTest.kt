package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Phone test 2026-12-16: the engine ran 9 parts, about 1.5 GB in all; four were page processes for one page (a
 * spare kept ready, and per-site ones). Without them: 6 parts, about 1.2 GB, and music, ads and recovery still work.
 */
class EnginePrefsTest {
    @Test
    fun noSparePageProcess_andNoProcessPerSite() {
        val yaml = EnginePrefs.yaml()
        assertTrue(yaml, "  dom.ipc.processPrelaunch.enabled: false" in yaml.lines())
        assertTrue(yaml, "  fission.autostart: false" in yaml.lines())
    }

    @Test
    fun theFile_isGeckoViewsConfigFormat() {
        assertEquals("prefs:", EnginePrefs.yaml().lines().first())
    }
}
