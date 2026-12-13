package io.github.nike442.despotifuck.engine

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Clock times for the app's log, so a copied log shows when things happened. */
object LogTime {
    private val CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val DATED = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss.SSS")

    fun clock(atMs: Long, zone: ZoneId = ZoneId.systemDefault()): String = Instant.ofEpochMilli(atMs).atZone(zone).format(CLOCK)

    fun stamp(line: String, atMs: Long, zone: ZoneId = ZoneId.systemDefault()): String = clock(atMs, zone) + " " + line

    /** For the log file ([LogFile]), which spans days and app restarts: the date and the milliseconds too. */
    fun fileStamp(line: String, atMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(atMs).atZone(zone).format(DATED) + " " + line
}
