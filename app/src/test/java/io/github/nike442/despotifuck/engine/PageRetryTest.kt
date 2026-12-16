package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageRetryTest {
    @Test
    fun pageFailedThenInternetBack_reloads() {
        // 2026-12-15: started offline, the page failed to load and nothing ever loaded it again
        val r = PageRetry()
        r.pageFinished(success = false)
        assertTrue(r.internetBack(nowMs = 0))
    }

    @Test
    fun pageLoaded_internetBackDoesNothing() {
        val r = PageRetry()
        r.pageFinished(success = true)
        assertFalse(r.internetBack(nowMs = 0))
    }

    @Test
    fun beforeAnyPageFinished_internetBackDoesNothing() {
        assertFalse(PageRetry().internetBack(nowMs = 0)) // the first load is still on its way
    }

    @Test
    fun oneReloadAtATime() {
        val r = PageRetry()
        r.pageFinished(success = false)
        assertTrue(r.internetBack(nowMs = 0))
        assertFalse(r.internetBack(nowMs = 60_000)) // that reload hasn't finished yet
    }

    @Test
    fun theReloadFailingToo_triesAgainOnTheNextSign() {
        val r = PageRetry()
        r.pageFinished(success = false)
        assertTrue(r.internetBack(nowMs = 0))
        r.pageFinished(success = false)
        assertFalse(r.internetBack(nowMs = PageRetry.MIN_GAP_MS - 1)) // not in a tight loop
        assertTrue(r.internetBack(nowMs = PageRetry.MIN_GAP_MS))
    }

    @Test
    fun aLaterGoodLoad_clearsTheFailure() {
        val r = PageRetry()
        r.pageFinished(success = false)
        r.pageFinished(success = true) // e.g. Debug → Reload worked
        assertFalse(r.internetBack(nowMs = 0))
    }

    // review 2026-12-15: Gecko also reports an interrupted load (a redirect while logging in) as a failure, and Android
    // re-checks a working internet often; only the internet coming back may reload the page.

    @Test
    fun internetStillThere_afterAFailedLoad_doesNotReload() {
        val r = PageRetry()
        r.pageFinished(success = true)
        assertFalse(r.internetBack(nowMs = 0)) // the internet was there all along
        r.pageFinished(success = false) // an interrupted load
        assertFalse(r.internetBack(nowMs = 60_000))
    }

    @Test
    fun internetLostThenBack_afterAFailedLoad_reloads() {
        val r = PageRetry()
        r.pageFinished(success = true)
        assertFalse(r.internetBack(nowMs = 0))
        r.internetLost()
        r.pageFinished(success = false)
        assertTrue(r.internetBack(nowMs = 60_000))
    }
}
