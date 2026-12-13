package io.github.nike442.despotifuck.spotify

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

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

    // ---- Now Playing (M3) ----

    private val cluster = """{"v":1,"trackUri":"spotify:track:fixtureNow1","shuffle":true,"repeat":"context",
        "context":{"uri":"spotify:playlist:fixtureP1","kind":"playlist","name":"Fixture Playlist"},
        "next":["spotify:track:fixtureQ1","spotify:track:fixtureQ2"],"trackTitle":"Fixture Now Song"}"""

    @Test
    fun playerState_readsAll() {
        assertEquals(
            PlayerState(
                trackUri = "spotify:track:fixtureNow1",
                shuffle = true,
                repeat = Repeat.CONTEXT,
                context = PlayingContext("spotify:playlist:fixtureP1", "playlist", "Fixture Playlist"),
                next = listOf("spotify:track:fixtureQ1", "spotify:track:fixtureQ2"),
                trackTitle = "Fixture Now Song",
            ),
            Models.playerState(JSONObject(cluster)),
        )
    }

    @Test
    fun playerState_nothingPlaying() {
        val empty = """{"v":1,"trackUri":null,"shuffle":false,"repeat":"off","context":null,"next":[]}"""
        assertEquals(PlayerState(null, false, Repeat.OFF, null, emptyList()), Models.playerState(JSONObject(empty)))
    }

    @Test
    fun playerState_badRepeat_isRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            Models.playerState(JSONObject(cluster.replace("\"context\",\n", "\"all\",\n")))
        }
    }

    @Test
    fun repeat_cyclesOffContextTrack() {
        assertEquals(listOf(Repeat.CONTEXT, Repeat.TRACK, Repeat.OFF), listOf(Repeat.OFF.next(), Repeat.CONTEXT.next(), Repeat.TRACK.next()))
        assertEquals(listOf("off", "context", "track"), Repeat.entries.map { it.wire })
    }

    @Test
    fun tracksInfo_reads() {
        val o = JSONObject("""{"v":1,"tracks":[{"uri":"spotify:track:fixtureNow1","title":"Fixture Now Song",
            "artists":[{"uri":"spotify:artist:fixtureAr1","name":"Fixture Artist"},{"uri":"spotify:artist:fixtureAr2","name":"Fixture Artist Two"}],
            "album":{"uri":"spotify:album:fixtureAl1","name":"Fixture Album"},"imageUrl":null,"durationMs":215000}]}""")
        assertEquals(
            listOf(
                TrackInfo(
                    uri = "spotify:track:fixtureNow1",
                    title = "Fixture Now Song",
                    artists = listOf(NamedUri("spotify:artist:fixtureAr1", "Fixture Artist"), NamedUri("spotify:artist:fixtureAr2", "Fixture Artist Two")),
                    album = NamedUri("spotify:album:fixtureAl1", "Fixture Album"),
                    imageUrl = null,
                    durationMs = 215000,
                ),
            ),
            Models.tracksInfo(o),
        )
    }

    @Test
    fun saved_reads() {
        assertEquals(true, Models.saved(JSONObject("""{"v":1,"liked":true}""")))
        assertEquals(false, Models.saved(JSONObject("""{"v":1,"liked":false}""")))
    }

    @Test
    fun canvas_null() {
        assertEquals(null, Models.canvas(JSONObject("""{"v":1,"videoUrl":null}""")))
        assertEquals("https://canvaz.scdn.co/x.mp4", Models.canvas(JSONObject("""{"v":1,"videoUrl":"https://canvaz.scdn.co/x.mp4"}""")))
    }

    @Test
    fun lyrics_synced() {
        val o = JSONObject("""{"v":1,"synced":true,"lines":[{"ms":1000,"text":"Fixture line one"},{"ms":9000,"text":""}]}""")
        assertEquals(
            io.github.nike442.despotifuck.lyrics.LyricsText(
                synced = true,
                lines = listOf(io.github.nike442.despotifuck.lyrics.LyricLine(1000, "Fixture line one"), io.github.nike442.despotifuck.lyrics.LyricLine(9000, "")),
            ),
            Models.lyrics(o),
        )
    }

    @Test
    fun lyrics_unsynced_hasNoTimes() {
        val o = JSONObject("""{"v":1,"synced":false,"lines":[{"ms":null,"text":"Fixture plain one"}]}""")
        assertEquals(listOf(io.github.nike442.despotifuck.lyrics.LyricLine(null, "Fixture plain one")), Models.lyrics(o)!!.lines)
    }

    @Test
    fun lyrics_syncedWithAMissingTime_isRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            Models.lyrics(JSONObject("""{"v":1,"synced":true,"lines":[{"ms":null,"text":"a"}]}"""))
        }
    }

    @Test
    fun lyrics_noLines_isNull() {
        assertEquals(null, Models.lyrics(JSONObject("""{"v":1,"synced":false,"lines":[]}""")))
    }

    // ---- M3b: playlists ----

    @Test
    fun editablePage_readsPlaylistsAndFolders() {
        val o = JSONObject(
            """{"v":1,"offset":0,"total":4,"next":4,"items":[
            {"kind":"playlist","uri":"spotify:playlist:e1","name":"Gym","imageUrl":"https://i.scdn.co/image/e1","holds":true},
            {"kind":"playlist","uri":"spotify:playlist:e2","name":"Chill","imageUrl":null,"holds":false},
            {"kind":"folder","uri":"spotify:user:u:folder:f1","name":"F"}]}""",
        )
        assertEquals(
            Page(
                0, 4,
                listOf(
                    EditableEntry("spotify:playlist:e1", "Gym", "https://i.scdn.co/image/e1", folder = false, holds = true),
                    EditableEntry("spotify:playlist:e2", "Chill", null, folder = false, holds = false),
                    EditableEntry("spotify:user:u:folder:f1", "F", null, folder = true, holds = null),
                ),
                4,
            ),
            Models.editablePage(o),
        )
    }

    @Test
    fun canEdit_reads() {
        assertEquals(true, Models.canEdit(JSONObject("""{"v":1,"canEdit":true}""")))
        assertEquals(false, Models.canEdit(JSONObject("""{"v":1,"canEdit":false}""")))
    }

    @Test
    fun suggestions_readsTracks() {
        val o = JSONObject(
            """{"v":1,"tracks":[{"uri":"spotify:track:s1","uid":null,"title":"S","artists":["A","B"],"album":"Al",
            "imageUrl":null,"durationMs":180000,"playable":true}]}""",
        )
        assertEquals(
            listOf(TrackItem("spotify:track:s1", null, "S", listOf("A", "B"), "Al", null, 180_000L, true)),
            Models.suggestions(o),
        )
    }

    // ---- M4: Home tiles and the profile picture ----

    @Test
    fun homeTiles_reads() {
        val o = JSONObject(
            """{"v":1,"tiles":[
              {"kind":"playlist","uri":"spotify:playlist:p1","name":"Gym","imageUrl":"https://i/p1"},
              {"kind":"liked","uri":"spotify:user:u:collection","name":"Liked Songs","imageUrl":null},
              {"kind":"podcast","uri":"spotify:show:s1","name":"Pod","imageUrl":null},
              {"kind":"album","uri":"spotify:album:a1","name":"Al","imageUrl":"https://i/a1"},
              {"kind":"artist","uri":"spotify:artist:r1","name":"Ar","imageUrl":null}]}""",
        )
        assertEquals(
            listOf(
                HomeTile(TileKind.Playlist, "spotify:playlist:p1", "Gym", "https://i/p1"),
                HomeTile(TileKind.Liked, "spotify:user:u:collection", "Liked Songs", null),
                HomeTile(TileKind.Album, "spotify:album:a1", "Al", "https://i/a1"),
                HomeTile(TileKind.Artist, "spotify:artist:r1", "Ar", null),
            ),
            Models.homeTiles(o),
        )
    }

    @Test
    fun me_readsThePicture() {
        assertEquals(Me("u", "N", "https://i/av"), Models.me(JSONObject("""{"v":1,"userId":"u","name":"N","imageUrl":"https://i/av"}""")))
        assertEquals(Me("u", "N", null), Models.me(JSONObject("""{"v":1,"userId":"u","name":"N","imageUrl":null}""")))
        assertEquals(Me("u", "N", null), Models.me(JSONObject("""{"v":1,"userId":"u","name":"N"}""")))
    }

    @Test
    fun search_readsTheSongTotal() {
        assertEquals(57, Models.search(searchJson("null").put("tracksTotal", 57)).tracksTotal)
        assertNull(Models.search(searchJson("null")).tracksTotal)
    }

    @Test
    fun hasMoreSongs_onlyWhenSpotifyFoundMoreThanShown() {
        // 2026-12-13: "See all songs" showed even when there were no more songs to see
        val r = Models.search(searchJson("null"))
        assertFalse(r.copy(tracksTotal = 1).hasMoreSongs)
        assertTrue(r.copy(tracksTotal = 57).hasMoreSongs)
    }

    @Test
    fun hasMoreSongs_withoutATotal_aFullListMayHaveMore() {
        val r = Models.search(searchJson("null"))
        assertFalse(r.hasMoreSongs)
        assertTrue(r.copy(tracks = List(SpotifyLibrary.SEARCH_LIMIT) { r.tracks[0] }).hasMoreSongs)
    }
}
