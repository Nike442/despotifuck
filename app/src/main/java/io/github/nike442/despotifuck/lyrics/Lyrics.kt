package io.github.nike442.despotifuck.lyrics

/** One line of lyrics; [startMs] is when it's sung (null in lyrics without times). Empty [text] marks a gap. */
data class LyricLine(val startMs: Long?, val text: String)

/** A song's lyrics. [synced]: every line has a [LyricLine.startMs], in order. */
data class LyricsText(val synced: Boolean, val lines: List<LyricLine>)

enum class LyricsSource { SPOTIFY, LRCLIB }

/** What the Now Playing screen shows for a song. */
sealed interface Lyrics {
    data class Found(val text: LyricsText, val source: LyricsSource) : Lyrics

    data object None : Lyrics
}

/** The line being sung at [positionMs]: the last one that has started; -1 before the first, or without times. */
fun LyricsText.lineAt(positionMs: Long): Int {
    if (!synced) return -1
    var found = -1
    for (i in lines.indices) {
        val start = lines[i].startMs ?: return -1
        if (start <= positionMs) found = i else break
    }
    return found
}
