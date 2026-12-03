package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdDetectorTest {
    @Test
    fun spotifyAudioAd_isAd() {
        assertTrue(AdDetector.isAd("Advertisement", ""))
        assertTrue(AdDetector.isAd("  advertisement ", ""))
    }

    @Test
    fun normalTrack_isNotAd() {
        assertFalse(AdDetector.isAd("Borderline", "Tame Impala"))
        assertFalse(AdDetector.isAd("", ""))
    }

    @Test
    fun songThatMerelyContainsTheWord_isNotAd() {
        assertFalse(AdDetector.isAd("Advertisement Blues", "Some Band"))
        assertFalse(AdDetector.isAd("Advertisement", "Some Band"))
    }
}
