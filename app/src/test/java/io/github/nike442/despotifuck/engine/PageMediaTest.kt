package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class PageMediaTest {
    @Test
    fun update_keepsWhatThePageSaid() {
        val m = PageMedia()
        m.update { it.copy(title = "fixture title", artist = "fixture artist") }
        assertEquals(true, m.update { it.copy(playing = true) }.let { it.title == "fixture title" && it.playing })
    }

    @Test
    fun forget_thenALatePause_carriesNoSong() {
        // M6 review: after Log out the old page's late pause must not bring the old song back to the card
        val m = PageMedia()
        m.update { it.copy(title = "fixture title", artist = "fixture artist", album = "fixture album", playing = true) }
        m.forget()
        assertEquals(MediaState(), m.update { it.copy(playing = false) })
    }
}
