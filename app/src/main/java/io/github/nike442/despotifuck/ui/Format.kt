package io.github.nike442.despotifuck.ui

/** 185000 → "3:05", 3723000 → "1:02:03"; zero or less → "0:00". */
fun formatDuration(ms: Long): String {
    if (ms <= 0) return "0:00"
    val seconds = ms / 1_000
    val h = seconds / 3_600
    val m = (seconds % 3_600) / 60
    val s = (seconds % 60).toString().padStart(2, '0')
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$s" else "$m:$s"
}

fun songCount(n: Int): String = if (n == 1) "1 song" else "$n songs"
