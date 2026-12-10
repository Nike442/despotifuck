package io.github.nike442.despotifuck.lyrics

import io.github.nike442.despotifuck.spotify.CallResult
import io.github.nike442.despotifuck.spotify.TrackInfo

/**
 * Picks a song's lyrics: Spotify timed → LRCLIB timed → Spotify plain → LRCLIB plain → none. With [spotifyFirst]
 * false, LRCLIB is asked first and Spotify only when LRCLIB has no timed lines.
 */
class LyricsLoader(
    private val spotify: suspend (TrackInfo) -> CallResult<LyricsText?>,
    private val lrclib: suspend (TrackInfo) -> LyricsText?,
    private val spotifyFirst: Boolean = SPOTIFY_FIRST,
) {
    suspend fun load(info: TrackInfo): Lyrics {
        val s: LyricsText?
        val l: LyricsText?
        if (spotifyFirst) {
            s = fromSpotify(info)
            if (s != null && s.synced) return Lyrics.Found(s, LyricsSource.SPOTIFY)
            l = lrclib(info)
            if (l != null && l.synced) return Lyrics.Found(l, LyricsSource.LRCLIB)
        } else {
            l = lrclib(info)
            if (l != null && l.synced) return Lyrics.Found(l, LyricsSource.LRCLIB)
            s = fromSpotify(info)
            if (s != null && s.synced) return Lyrics.Found(s, LyricsSource.SPOTIFY)
        }
        return when {
            s != null -> Lyrics.Found(s, LyricsSource.SPOTIFY)
            l != null -> Lyrics.Found(l, LyricsSource.LRCLIB)
            else -> Lyrics.None
        }
    }

    private suspend fun fromSpotify(info: TrackInfo): LyricsText? = (spotify(info) as? CallResult.Ok)?.value

    companion object {
        /** Spotify's lyrics are complete for a free account (capStatus UNCAPPED, checked 2026-12-09). */
        const val SPOTIFY_FIRST = true
    }
}
