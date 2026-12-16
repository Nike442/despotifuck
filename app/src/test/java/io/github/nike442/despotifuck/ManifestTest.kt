package io.github.nike442.despotifuck

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Stress test 2026-12-15: a dark-mode switch (One UI does it by itself at sunset), turning the phone or a font change
 * rebuilt the screen: the app went back to its first tab, the search was cleared and Now Playing closed. The screen
 * handles those changes itself instead (Compose redraws with the new settings).
 */
class ManifestTest {
    private val activity = Regex("<activity[^>]*android:name=\"\\.MainActivity\"[^>]*>", RegexOption.DOT_MATCHES_ALL)
        .find(File("src/main/AndroidManifest.xml").readText())?.value.orEmpty()

    @Test
    fun theScreen_handlesSettingChangesItself() {
        val handled = Regex("android:configChanges=\"([^\"]*)\"").find(activity)?.groupValues?.get(1).orEmpty().split("|")
        for (change in listOf("uiMode", "orientation", "screenSize", "smallestScreenSize", "screenLayout", "fontScale", "density", "locale", "layoutDirection", "keyboardHidden")) {
            assertTrue("$change not handled", change in handled)
        }
    }

    /** Niko, 2026-12-16: in landscape the picture pushed Now Playing's controls off screen; the app stays upright. */
    @Test
    fun theScreen_staysInPortrait() {
        assertTrue("not locked to portrait", "android:screenOrientation=\"portrait\"" in activity)
    }
}
