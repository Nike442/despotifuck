package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SongIdTest {
    private val uri = "spotify:track:fixtureNow1"

    @Test
    fun resolve_signalAfterTheChange_isUsed() {
        assertEquals(uri, SongId.resolve(uri, signalAtMs = 10_150, songChangeAtMs = 10_000))
    }

    @Test
    fun resolve_signalJustBefore_isUsed() {
        assertEquals(uri, SongId.resolve(uri, signalAtMs = 8_700, songChangeAtMs = 10_000)) // the page shown: 1.3 s before
    }

    @Test
    fun resolve_oldSignal_isNull() {
        assertNull(SongId.resolve(uri, signalAtMs = 1_000, songChangeAtMs = 200_000)) // no signal for the new song
    }

    @Test
    fun resolve_noSignal_isNull() {
        assertNull(SongId.resolve(null, signalAtMs = 0, songChangeAtMs = 10_000))
    }

    @Test
    fun resolve_noSongChangeYet_usesTheSignal() {
        assertEquals(uri, SongId.resolve(uri, signalAtMs = 5_000, songChangeAtMs = 0))
    }
}
