package io.github.nike442.despotifuck.spotify

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ModelsTest {
    @Test
    fun me_parses() {
        assertEquals(
            Me("fixtureuser", "Fixture Name"),
            Models.me(JSONObject("""{"v":1,"userId":"fixtureuser","name":"Fixture Name"}""")),
        )
    }

    @Test
    fun wrongVersion_throws() {
        assertThrows(IllegalArgumentException::class.java) {
            Models.me(JSONObject("""{"v":2,"userId":"fixtureuser","name":"Fixture Name"}"""))
        }
    }

    @Test
    fun missingField_throws() {
        assertThrows(IllegalArgumentException::class.java) {
            Models.me(JSONObject("""{"v":1,"name":"Fixture Name"}"""))
        }
    }

    @Test
    fun playlistPage_parses() {
        val o = JSONObject(
            """{"v":1,"offset":0,"total":4,"next":4,"items":[
              {"uri":"spotify:playlist:fixtureA","name":"Fixture Playlist A","owner":"Fixture Owner","imageUrl":"https://i.scdn.co/image/fixtureA"},
              {"uri":"spotify:playlist:fixtureB","name":"Fixture Playlist B","owner":"Fixture Owner","imageUrl":null}]}"""
        )
        assertEquals(
            Page(
                0, 4,
                listOf(
                    PlaylistSummary("spotify:playlist:fixtureA", "Fixture Playlist A", "Fixture Owner", "https://i.scdn.co/image/fixtureA"),
                    PlaylistSummary("spotify:playlist:fixtureB", "Fixture Playlist B", "Fixture Owner", null),
                ),
                next = 4,
            ),
            Models.playlistPage(o),
        )
    }

    @Test
    fun trackPage_parsesNullables() {
        val o = JSONObject(
            """{"v":1,"offset":0,"total":2,"next":1,"contextUri":"spotify:playlist:liked","header":null,"items":[
              {"uri":"spotify:track:fixtureL1","uid":null,"title":"Fixture Liked 1","artists":["Fixture Artist"],
               "album":"Fixture Album","imageUrl":null,"durationMs":200001,"playable":true}]}"""
        )
        assertEquals(
            TrackPage(
                Page(0, 2, listOf(TrackItem("spotify:track:fixtureL1", null, "Fixture Liked 1", listOf("Fixture Artist"), "Fixture Album", null, 200001L, true)), next = 1),
                "spotify:playlist:liked",
                null,
            ),
            Models.trackPage(o),
        )
    }

    @Test
    fun trackPage_parsesHeaderAndUid() {
        val o = JSONObject(
            """{"v":1,"offset":100,"total":300,"next":200,"contextUri":"spotify:playlist:fixtureA",
              "header":{"name":"Fixture Playlist A","owner":"Fixture Owner","imageUrl":"https://i.scdn.co/image/fixtureA"},
              "items":[{"uri":"spotify:track:fixtureT1","uid":"fixtureU1","title":"Fixture Song 1","artists":["Fixture Artist","Fixture Feat"],
               "album":"Fixture Album","imageUrl":"https://i.scdn.co/image/fixtureC1","durationMs":185000,"playable":false}]}"""
        )
        val page = Models.trackPage(o)
        assertEquals(PlaylistHeader("Fixture Playlist A", "Fixture Owner", "https://i.scdn.co/image/fixtureA"), page.header)
        assertEquals(100, page.page.offset)
        assertEquals(200, page.page.next)
        assertEquals("fixtureU1", page.page.items[0].uid)
        assertEquals(listOf("Fixture Artist", "Fixture Feat"), page.page.items[0].artists)
        assertEquals(false, page.page.items[0].playable)
    }
}
