package io.github.nike442.despotifuck.engine

/** Spotify's web player reports audio ads through the media session as "Advertisement" with no artist. */
object AdDetector {
    fun isAd(title: String, artist: String): Boolean =
        title.trim().equals("Advertisement", ignoreCase = true) && artist.isBlank()
}
