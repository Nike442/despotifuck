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

    // ---- Search, artist (M2) ----

    private val art = "https://i.scdn.co/image/"
    private val songJson = """{"uri":"spotify:track:fixtureS1","uid":null,"title":"Fixture Search Song 1","artists":["Fixture Artist"],"album":"Fixture Album","imageUrl":"https://i.scdn.co/image/fixtureAl1","durationMs":185000,"playable":true}"""
    private val song = TrackItem("spotify:track:fixtureS1", null, "Fixture Search Song 1", listOf("Fixture Artist"), "Fixture Album", art + "fixtureAl1", 185000, true)
    private val artistJson = """{"uri":"spotify:artist:fixtureAr1","name":"Fixture Artist","imageUrl":"https://i.scdn.co/image/fixtureAr1"}"""
    private val artist = ArtistSummary("spotify:artist:fixtureAr1", "Fixture Artist", art + "fixtureAr1")
    private val albumJson = """{"uri":"spotify:album:fixtureAl1","name":"Fixture Album","artists":["Fixture Artist"],"year":2020,"imageUrl":"https://i.scdn.co/image/fixtureAl1"}"""
    private val album = AlbumSummary("spotify:album:fixtureAl1", "Fixture Album", listOf("Fixture Artist"), 2020, art + "fixtureAl1")
    private val playlistJson = """{"uri":"spotify:playlist:fixtureP1","name":"Fixture Public Playlist","owner":"Fixture Owner","imageUrl":null}"""
    private val playlist = PlaylistSummary("spotify:playlist:fixtureP1", "Fixture Public Playlist", "Fixture Owner", null)

    private fun searchJson(top: String) = JSONObject(
        """{"v":1,"query":"fixture","top":$top,"tracks":[$songJson],"artists":[$artistJson,{"uri":"spotify:artist:fixtureAr2","name":"Fixture Artist Two","imageUrl":null}],"albums":[$albumJson],"playlists":[$playlistJson]}"""
    )

    @Test
    fun search_parsesEverySection() {
        assertEquals(
            SearchResults(
                query = "fixture",
                top = TopResult.Artist(artist),
                tracks = listOf(song),
                artists = listOf(artist, ArtistSummary("spotify:artist:fixtureAr2", "Fixture Artist Two", null)),
                albums = listOf(album),
                playlists = listOf(playlist),
            ),
            Models.search(searchJson("""{"kind":"artist","item":$artistJson}""")),
        )
    }

    @Test
    fun search_eachTopKind() {
        assertEquals(TopResult.Song(song), Models.search(searchJson("""{"kind":"track","item":$songJson}""")).top)
        assertEquals(TopResult.Album(album), Models.search(searchJson("""{"kind":"album","item":$albumJson}""")).top)
        assertEquals(TopResult.Playlist(playlist), Models.search(searchJson("""{"kind":"playlist","item":$playlistJson}""")).top)
        assertThrows(IllegalArgumentException::class.java) { Models.search(searchJson("""{"kind":"other","item":{}}""")) }
    }

    @Test
    fun search_nullTopAndYear() {
        val r = Models.search(
            JSONObject("""{"v":1,"query":"q","top":null,"tracks":[],"artists":[],"albums":[{"uri":"spotify:album:x","name":"X","artists":[],"year":null,"imageUrl":null}],"playlists":[]}""")
        )
        assertEquals(null, r.top)
        assertEquals(AlbumSummary("spotify:album:x", "X", emptyList(), null, null), r.albums.single())
    }

    @Test
    fun artist_parses() {
        val popular = "spotify:list:popular-release-segments-main-roles:artist_fixtureAr1"
        assertEquals(
            ArtistPage(
                uri = "spotify:artist:fixtureAr1",
                name = "Fixture Artist",
                imageUrl = art + "fixtureAr1",
                contextUri = "spotify:artist:fixtureAr1",
                tracksContextUri = popular,
                tracks = listOf(song),
                albums = listOf(album),
            ),
            Models.artist(
                JSONObject(
                    """{"v":1,"uri":"spotify:artist:fixtureAr1","name":"Fixture Artist","imageUrl":"https://i.scdn.co/image/fixtureAr1","contextUri":"spotify:artist:fixtureAr1","tracksContextUri":"$popular","tracks":[$songJson],"albums":[$albumJson]}"""
                )
            ),
        )
    }
}
