package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Stress test 2026-12-15: skips less than ~1 s apart reached Spotify's page while it was still loading the last one,
 * and it lost about half of them (6 presses 0.7 s apart moved 3 songs). Skips 1 s or more apart all landed. The
 * queue keeps every press and sends them [SkipQueue.GAP_MS] apart.
 */
class SkipQueueTest {
    private val next = PlayerCommand.NEXT
    private val prev = PlayerCommand.PREV
    private val gap = SkipQueue.GAP_MS

    @Test
    fun aSkipWithNothingRecent_goesAtOnce() {
        assertEquals(next, SkipQueue().press(next, nowMs = 0))
    }

    @Test
    fun skipsCloseTogether_goOneGapApart() {
        val q = SkipQueue()
        q.press(next, nowMs = 0)
        assertNull(q.press(next, nowMs = 100))
        assertNull(q.press(next, nowMs = 200))
        assertNull(q.tick(nowMs = gap - 1))
        assertEquals(next, q.tick(nowMs = gap))
        assertNull(q.tick(nowMs = 2 * gap - 1))
        assertEquals(next, q.tick(nowMs = 2 * gap))
        assertNull(q.tick(nowMs = 3 * gap)) // all three sent
    }

    @Test
    fun aPressAfterTheGap_goesAtOnce() {
        val q = SkipQueue()
        q.press(next, nowMs = 0)
        assertEquals(prev, q.press(prev, nowMs = gap))
    }

    @Test
    fun nextThenPrevious_cancelOut() {
        val q = SkipQueue()
        q.press(next, nowMs = 0)
        q.press(next, nowMs = 100)
        q.press(prev, nowMs = 200)
        assertNull(q.tick(nowMs = gap))
    }

    @Test
    fun previousesWait_too() {
        val q = SkipQueue()
        q.press(prev, nowMs = 0)
        assertNull(q.press(prev, nowMs = 300))
        assertEquals(prev, q.tick(nowMs = gap))
    }

    @Test
    fun theQueue_holdsAtMostMaxPending() {
        val q = SkipQueue()
        q.press(next, nowMs = 0)
        repeat(20) { q.press(next, nowMs = 10L + it) }
        var sent = 0
        var t = gap
        while (q.tick(t) != null) { sent++; t += gap }
        assertEquals(SkipQueue.MAX_PENDING, sent)
    }

    @Test
    fun clear_dropsWhatIsQueued() {
        // an ad started: Spotify takes no skips during it
        val q = SkipQueue()
        q.press(next, nowMs = 0)
        q.press(next, nowMs = 100)
        q.clear()
        assertNull(q.tick(nowMs = gap))
    }

    @Test
    fun waitMs_saysWhenTheNextQueuedSkipGoes() {
        val q = SkipQueue()
        q.press(next, nowMs = 100)
        assertNull(q.waitMs(nowMs = 150)) // nothing queued
        q.press(next, nowMs = 150)
        assertEquals(gap - 50, q.waitMs(nowMs = 150))
    }
}
