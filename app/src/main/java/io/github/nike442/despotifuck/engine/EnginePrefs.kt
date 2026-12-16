package io.github.nike442.despotifuck.engine

/**
 * Settings for the browser engine, written to a small file GeckoView reads when it starts
 * (`GeckoRuntimeSettings.configFilePath`).
 *
 * Phone test 2026-12-16: the engine ran 9 parts, about 1.5 GB in all, four of them page processes for the one page
 * we show: a spare one kept ready for a next tab (we never open one) and one per site the page pulls in. Without
 * them: 6 parts, about 1.2 GB. Music, the ad blocker, our extension and the rebuild after Android closes the page
 * all still worked. We only ever load open.spotify.com, so keeping sites apart buys nothing here.
 */
object EnginePrefs {
    private val prefs = linkedMapOf(
        "dom.ipc.processPrelaunch.enabled" to false, // no spare page process kept ready
        "fission.autostart" to false, // no separate process per site
    )

    fun yaml(): String = buildString {
        appendLine("prefs:")
        prefs.forEach { (name, value) -> appendLine("  $name: $value") }
    }
}
