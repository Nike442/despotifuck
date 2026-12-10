package io.github.nike442.despotifuck.lyrics

/** One line of lyrics; [startMs] is when it's sung (null in lyrics without times). Empty [text] marks a gap. */
data class LyricLine(val startMs: Long?, val text: String)

/** A song's lyrics. [synced]: every line has a [LyricLine.startMs], in order. */
data class LyricsText(val synced: Boolean, val lines: List<LyricLine>)
