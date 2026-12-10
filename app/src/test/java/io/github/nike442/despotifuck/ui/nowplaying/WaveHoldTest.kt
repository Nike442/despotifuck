package io.github.nike442.despotifuck.ui.nowplaying

import org.junit.Assert.assertEquals
import org.junit.Test

class WaveHoldTest {
    private data class W(val song: String, val picture: Any?, val extra: Int = 0)

    private val oldPicture = Any()
    private val newPicture = Any()
    private fun hold() = WaveHold(W("old", oldPicture), songOf = { it.song }, pictureOf = { it.picture })

    @Test
    fun sameSong_changesShowAtOnce() {
        val h = hold()
        assertEquals(W("old", oldPicture, extra = 1), h.pick(W("old", oldPicture, extra = 1), waited = false))
    }

    @Test
    fun newSong_waitsForItsPicture() {
        val h = hold()
        assertEquals(W("old", oldPicture), h.pick(W("new", oldPicture), waited = false)) // title first, picture later
        assertEquals(W("new", newPicture), h.pick(W("new", newPicture), waited = false))
    }

    @Test
    fun newSong_withoutANewPicture_showsAfterTheWait() {
        val h = hold()
        assertEquals(W("old", oldPicture), h.pick(W("new", oldPicture), waited = false))
        assertEquals(W("new", oldPicture), h.pick(W("new", oldPicture), waited = true))
    }
}
