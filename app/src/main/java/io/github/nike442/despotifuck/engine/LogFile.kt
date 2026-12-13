package io.github.nike442.despotifuck.engine

import java.io.File

/**
 * The app's log, also kept on disk (`files/dsf-log.txt`) so it survives the app being closed or swiped away: a slow
 * or broken start can be read afterwards with `adb shell run-as io.github.nike442.despotifuck cat files/dsf-log.txt`.
 * Past [maxBytes] it starts a fresh file and keeps the previous one (`dsf-log.old.txt`), so it never grows without end.
 * Like the rest of the log it carries no song or playlist names.
 */
class LogFile(dir: File, private val maxBytes: Long = MAX_BYTES) {
    private val current = File(dir, NAME)
    private val previous = File(dir, OLD_NAME)

    fun append(line: String) {
        val adding = line.toByteArray().size + 1L
        if (current.exists() && current.length() + adding > maxBytes) {
            previous.delete()
            current.renameTo(previous)
        }
        current.appendText(line + "\n")
    }

    companion object {
        const val NAME = "dsf-log.txt"
        const val OLD_NAME = "dsf-log.old.txt"
        const val MAX_BYTES = 1_000_000L
    }
}
