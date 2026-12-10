package io.github.nike442.despotifuck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenRequestTest {
    @Test
    fun nowPlaying_opens() {
        assertEquals("dsf_open", OpenRequest.EXTRA)
        assertTrue(OpenRequest.wantsNowPlaying(OpenRequest.NOW_PLAYING))
        assertTrue(OpenRequest.wantsNowPlaying("now-playing"))
    }

    @Test
    fun otherOrNull_doesNot() {
        assertFalse(OpenRequest.wantsNowPlaying(null))
        assertFalse(OpenRequest.wantsNowPlaying(""))
        assertFalse(OpenRequest.wantsNowPlaying("search"))
    }
}
