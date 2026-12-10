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

    @Test
    fun describeUnreadable_showsTypeAndLengthOnly() {
        val json = """{"v":1,"type":"result","id":"x","ok":true,"data":{"title":"Fixture Song"}}"""
        assertEquals("type=result length=${json.length}", PageMessageParser.describeUnreadable(json))
        assertEquals("type=? length=5", PageMessageParser.describeUnreadable("hello"))
    }

    @Test
    fun parse_resultOk_keepsDataJson() {
        val msg = PageMessageParser.parse("""{"v":1,"type":"result","id":3,"ok":true,"data":{"v":1,"userId":"u"}}""")
        val r = msg as PageMessage.Result
        assertEquals(3, r.id)
        assertNull(r.error)
        assertEquals("u", org.json.JSONObject(r.data!!).getString("userId"))
    }

    @Test
    fun parse_resultError() {
        assertEquals(
            PageMessage.Result(4, null, "http-500"),
            PageMessageParser.parse("""{"v":1,"type":"result","id":4,"ok":false,"error":"http-500"}"""),
        )
    }

    @Test
    fun parse_resultWithoutId_returnsNull() {
        assertNull(PageMessageParser.parse("""{"v":1,"type":"result","ok":false,"error":"x"}"""))
    }

    @Test
    fun parse_track() {
        assertEquals(
            PageMessage.Track("spotify:track:fixtureNow1"),
            PageMessageParser.parse("""{"v":1,"type":"track","uri":"spotify:track:fixtureNow1"}"""),
        )
    }

    @Test
    fun parse_track_notATrackUri_isNull() {
        assertNull(PageMessageParser.parse("""{"v":1,"type":"track","uri":"spotify:episode:x"}"""))
        assertNull(PageMessageParser.parse("""{"v":1,"type":"track","uri":""}"""))
        assertNull(PageMessageParser.parse("""{"v":1,"type":"track"}"""))
    }
}
