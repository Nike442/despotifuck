package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdFilterTest {
    private val filter = AdFilter(
        listOf(
            "host:doubleclick.net",
            "path:spclient.wg.spotify.com|/ads/",
            "path:spclient.wg.spotify.com|/ad-logic/",
        )
    )

    @Test
    fun shouldBlock_subdomainOfBlockedHost() {
        assertTrue(filter.shouldBlock("https://pubads.g.doubleclick.net/gampad/ads"))
    }

    @Test
    fun shouldBlock_adPathOnSpclient() {
        assertTrue(filter.shouldBlock("https://spclient.wg.spotify.com/ads/v1/ads/hpto"))
    }

    @Test
    fun allows_nonAdPathOnSpclient() {
        assertFalse(filter.shouldBlock("https://spclient.wg.spotify.com/connect-state/v1/devices"))
    }

    @Test
    fun allows_corePage() {
        assertFalse(filter.shouldBlock("https://open.spotify.com/playlist/abc"))
    }

    @Test
    fun allows_lookalikeHost() {
        assertFalse(filter.shouldBlock("https://notdoubleclick.net/x"))
    }

    @Test
    fun shouldBlock_garbageUrl_returnsFalse() {
        assertFalse(filter.shouldBlock(""))
        assertFalse(filter.shouldBlock("not a url"))
        assertFalse(filter.shouldBlock("data:text/plain,hi"))
    }

    @Test
    fun parsesCommentsAndBlankLines() {
        val f = AdFilter(listOf("# c", "", "host:ads.example"))
        assertTrue(f.shouldBlock("https://ads.example/"))
        assertFalse(f.shouldBlock("https://example.com/"))
        assertFalse(f.shouldBlock("https://open.spotify.com/"))
    }
}
