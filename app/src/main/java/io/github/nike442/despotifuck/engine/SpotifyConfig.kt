package io.github.nike442.despotifuck.engine

object SpotifyConfig {
    const val HOME_URL = "https://open.spotify.com/"

    /** Desktop Chrome on Windows. The web player needs the desktop site. Bump when Spotify complains. */
    const val DESKTOP_CHROME_MAJOR = "142"
    const val DESKTOP_CHROME_FULL = "142.0.7444.60"

    const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/142.0.0.0 Safari/537.36"

    val ADAPTER_ORIGINS = setOf("https://open.spotify.com", "https://accounts.spotify.com")
}
