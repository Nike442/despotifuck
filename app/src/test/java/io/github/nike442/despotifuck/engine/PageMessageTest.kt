package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageMessageTest {
    private val fullState =
        """{"v":1,"type":"state","title":"T","artist":"A","album":"B","artUrl":"u","playing":true,"positionMs":1500,"durationMs":200000,"isAd":false}"""

    @Test
    fun parse_state_allFields() {
        assertEquals(
            PageMessage.State("T", "A", "B", "u", true, 1500L, 200000L, false),
            PageMessageParser.parse(fullState),
        )
    }

    @Test
    fun parse_state_nullArt() {
        val msg = PageMessageParser.parse(fullState.replace("\"artUrl\":\"u\"", "\"artUrl\":null"))
        assertNull((msg as PageMessage.State).artUrl)
    }

    @Test
    fun parse_auth() {
        assertEquals(PageMessage.Auth(false), PageMessageParser.parse("""{"v":1,"type":"auth","loggedIn":false}"""))
    }

    @Test
    fun parse_log() {
        assertEquals(PageMessage.Log("hi"), PageMessageParser.parse("""{"v":1,"type":"log","msg":"hi"}"""))
    }

    @Test
    fun parse_blocked() {
        assertEquals(
            PageMessage.Blocked("https://ads.example/x"),
            PageMessageParser.parse("""{"v":1,"type":"blocked","url":"https://ads.example/x"}"""),
        )
    }

    @Test
    fun parse_malformedJson_returnsNull() {
        assertNull(PageMessageParser.parse("{"))
    }

    @Test
    fun parse_unknownType_returnsNull() {
        assertNull(PageMessageParser.parse("""{"v":1,"type":"zzz"}"""))
    }

    @Test
    fun parse_missingField_returnsNull() {
        assertNull(PageMessageParser.parse(fullState.replace("\"title\":\"T\",", "")))
    }

    @Test
    fun parse_wrongVersion_returnsNull() {
        assertNull(PageMessageParser.parse(fullState.replace("\"v\":1", "\"v\":2")))
    }

    @Test
    fun parse_dump() {
        assertEquals(
            PageMessage.Dump("x", "{}"),
            PageMessageParser.parse("""{"v":1,"type":"dump","name":"x","body":"{}"}"""),
        )
    }
}
