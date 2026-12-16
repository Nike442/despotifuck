package io.github.nike442.despotifuck.engine

/**
 * Next/previous presses, sent to Spotify's page at most one per [GAP_MS].
 *
 * A skip that reached the page while it was still loading the last one got lost: in the stress test (2026-12-15),
 * 6 presses 0.7 s apart moved only 3 songs, and 0.3 s apart 1 to 3; 1 s or more apart, all 6 landed. Waiting for the
 * page to show the new song didn't work: it reports songs late, a skip behind. So a press within [GAP_MS] of the last
 * skip waits its turn ([tick]). Next and previous cancel each other out; at most [MAX_PENDING] wait. Replaces the old
 * half-second throttle, which dropped presses. Pure; [PlaybackService] owns it.
 */
class SkipQueue {
    private var pending = 0 // > 0: nexts waiting, < 0: previouses
    private var lastSentMs: Long? = null

    /** A press: the command to send now, or null when it waits its turn. */
    fun press(command: String, nowMs: Long): String? {
        val last = lastSentMs
        if (pending == 0 && (last == null || nowMs - last >= GAP_MS)) {
            lastSentMs = nowMs
            return command
        }
        pending = (pending + if (command == PlayerCommand.PREV) -1 else 1).coerceIn(-MAX_PENDING, MAX_PENDING)
        return null
    }

    /** Called when [waitMs] has passed: the next waiting command to send now, if any. */
    fun tick(nowMs: Long): String? {
        val last = lastSentMs ?: return null
        if (pending == 0 || nowMs - last < GAP_MS) return null
        val command = if (pending > 0) PlayerCommand.NEXT else PlayerCommand.PREV
        pending -= if (pending > 0) 1 else -1
        lastSentMs = nowMs
        return command
    }

    /** In how many ms to call [tick]; null with nothing waiting. */
    fun waitMs(nowMs: Long): Long? {
        val last = lastSentMs ?: return null
        return if (pending == 0) null else (last + GAP_MS - nowMs).coerceAtLeast(0)
    }

    /** Forget the waiting presses (an ad started: Spotify takes no skips during it). */
    fun clear() {
        pending = 0
    }

    companion object {
        /** Skips 1–1.5 s apart all landed in the stress test; 1.2 s still lost 1 of 6 (the first skip loads longest). */
        const val GAP_MS = 1_500L
        const val MAX_PENDING = 5
    }
}
