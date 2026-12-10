package io.github.nike442.despotifuck.lyrics

/** Reads LRC text: "[mm:ss.xx]words" lines are timed; text without time tags is plain lyrics. */
object Lrc {
    private val TIME = Regex("""^\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val TAG = Regex("""^\[[A-Za-z#]+:.*]$""")

    fun parse(text: String): LyricsText? {
        val timed = mutableListOf<LyricLine>()
        val plain = mutableListOf<String>()
        for (raw in text.lines()) {
            var rest = raw.trim()
            val times = mutableListOf<Long>()
            while (true) {
                val m = TIME.find(rest) ?: break
                times += ms(m.groupValues[1], m.groupValues[2], m.groupValues[3])
                rest = rest.substring(m.value.length).trimStart()
            }
            when {
                times.isNotEmpty() -> times.forEach { timed += LyricLine(it, rest.trim()) }
                TAG.matches(rest) -> Unit // [ar:…], [offset:…] and other tags
                else -> plain += rest
            }
        }
        if (timed.isNotEmpty()) return LyricsText(true, timed.sortedBy { it.startMs })
        val lines = plain.dropWhile { it.isEmpty() }.dropLastWhile { it.isEmpty() }
        return if (lines.isEmpty()) null else LyricsText(false, lines.map { LyricLine(null, it) })
    }

    /** "1" = tenths, "12" = hundredths, "123" = milliseconds. */
    private fun ms(minutes: String, seconds: String, fraction: String): Long {
        val frac = when (fraction.length) {
            0 -> 0L
            1 -> fraction.toLong() * 100
            2 -> fraction.toLong() * 10
            else -> fraction.toLong()
        }
        return minutes.toLong() * 60_000 + seconds.toLong() * 1_000 + frac
    }
}
