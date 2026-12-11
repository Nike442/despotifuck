package io.github.nike442.despotifuck.ui.nowplaying

import io.github.nike442.despotifuck.lyrics.LyricsText
import io.github.nike442.despotifuck.spotify.PlayingContext

/** The small words on the Now Playing screens. */
object NowPlayingText {
    /** After a hand scroll, the lyrics stop following the song for this long. */
    const val FOLLOW_PAUSE_MS = 5_000L

    fun linedUp(n: Int): String = when (n) {
        0 -> "Nothing lined up"
        1 -> "1 song lined up"
        else -> "$n songs lined up"
    }

    /** The "playing from" chip: Spotify's name for it, else the name we know (one of Niko's playlists), else its kind. */
    fun contextLabel(context: PlayingContext?, knownName: String?): String? {
        if (context == null) return null
        return context.name?.takeIf { it.isNotBlank() }
            ?: knownName?.takeIf { it.isNotBlank() }
            ?: when (context.kind) {
                "playlist" -> "Playlist"
                "album" -> "Album"
                "artist" -> "Artist"
                "liked" -> "Liked Songs"
                "track" -> "Song"
                else -> "Spotify"
            }
    }

    /** Where tapping lyric line [index] jumps to: its start, for timed lyrics only (plain lyrics have no times). */
    fun tapTarget(text: LyricsText, index: Int): Long? =
        if (!text.synced) null else text.lines.getOrNull(index)?.startMs

    fun follow(lastHandScrollMs: Long?, nowMs: Long): Boolean =
        lastHandScrollMs == null || nowMs - lastHandScrollMs >= FOLLOW_PAUSE_MS
}
