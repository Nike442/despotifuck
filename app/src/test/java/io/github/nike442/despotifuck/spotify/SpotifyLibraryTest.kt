package io.github.nike442.despotifuck.spotify

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class SpotifyLibraryTest {
    private class FakeCaller(val answer: (fn: String, args: JSONObject, n: Int) -> CallResult<JSONObject>) : Caller {
        val seen = mutableListOf<Pair<String, JSONObject>>()
        override suspend fun call(fn: String, args: JSONObject): CallResult<JSONObject> {
            seen += fn to args
            return answer(fn, args, seen.size)
        }
    }

    private val delays = mutableListOf<Long>()
    private val logs = mutableListOf<String>()

    private fun library(caller: Caller) = SpotifyLibrary(caller, delayMs = { delays += it }, log = { logs += it }, clockMs = { 0L })

    private fun playlistsPage(offset: Int, count: Int, total: Int, next: Int = offset + count) = JSONObject()
        .put("v", 1).put("offset", offset).put("total", total).put("next", next)
        .put(
            "items",
            JSONArray((0 until count).map {
                JSONObject().put("uri", "spotify:playlist:p${offset + it}").put("name", "P").put("owner", "O").put("imageUrl", JSONObject.NULL)
            }),
        )

    private val me = JSONObject("""{"v":1,"userId":"fixtureuser","name":"Fixture Name"}""")
    private val trackPage = JSONObject("""{"v":1,"offset":0,"total":0,"next":0,"contextUri":"spotify:playlist:x","header":null,"items":[]}""")

    @Test
    fun playlists_fetchesAllPages() = runTest {
        val caller = FakeCaller { _, args, _ ->
            val offset = args.getInt("offset")
            CallResult.Ok(playlistsPage(offset, minOf(50, 120 - offset), 120))
        }

        val r = library(caller).playlists() as CallResult.Ok

        assertEquals(listOf(0, 50, 100), caller.seen.map { it.second.getInt("offset") })
        assertEquals(listOf(50, 50, 50), caller.seen.map { it.second.getInt("limit") })
        assertEquals(setOf("library.playlists"), caller.seen.map { it.first }.toSet())
        assertEquals(120, r.value.size)
        assertEquals("spotify:playlist:p119", r.value.last().uri)
    }

    @Test
    fun playlists_stopsOnEmptyPage() = runTest {
        val caller = FakeCaller { _, args, n -> CallResult.Ok(playlistsPage(args.getInt("offset"), if (n == 1) 50 else 0, 500)) }

        val r = library(caller).playlists() as CallResult.Ok

        assertEquals(2, caller.seen.size)
        assertEquals(50, r.value.size)
    }

    @Test
    fun playlists_failureOnLaterPage_isFailed() = runTest {
        val caller = FakeCaller { _, args, n ->
            if (n == 1) CallResult.Ok(playlistsPage(args.getInt("offset"), 50, 120)) else CallResult.Failed("network")
        }

        assertEquals(CallResult.Failed("network"), library(caller).playlists())
    }

    @Test
    fun authError_retriedOnceAfterDelay() = runTest {
        val caller = FakeCaller { _, _, n -> if (n == 1) CallResult.Failed("http-401") else CallResult.Ok(me) }

        val r = library(caller).me()

        assertEquals(CallResult.Ok(Me("fixtureuser", "Fixture Name")), r)
        assertEquals(2, caller.seen.size)
        assertEquals(listOf(2_000L), delays)
    }

    @Test
    fun authError_twice_isFailed() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Failed("http-401") }

        assertEquals(CallResult.Failed("http-401"), library(caller).me())
        assertEquals(2, caller.seen.size)
    }

    @Test
    fun playlists_advanceByWhatSpotifyReturned() = runTest {
        // Spotify sends at most 20 per page here, although 50 were asked for
        val caller = FakeCaller { _, args, _ ->
            val offset = args.getInt("offset")
            CallResult.Ok(playlistsPage(offset, minOf(20, 50 - offset), 50))
        }

        val r = library(caller).playlists() as CallResult.Ok

        assertEquals(listOf(0, 20, 40), caller.seen.map { it.second.getInt("offset") })
        assertEquals(50, r.value.size)
    }

    @Test
    fun failure_isLoggedWithFunctionAndCode() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Failed("http-500") }

        library(caller).playlistTracks("spotify:playlist:fixtureA", offset = 0)

        assertEquals(listOf("diag: call playlist.tracks failed http-500 0ms"), logs)
    }

    @Test
    fun authRetry_isLogged() = runTest {
        val caller = FakeCaller { _, _, n -> if (n == 1) CallResult.Failed("http-401") else CallResult.Ok(me) }

        library(caller).me()

        assertEquals(listOf("diag: call me got http-401, retrying in 2s"), logs)
    }

    @Test
    fun success_isNotLogged() = runTest {
        library(FakeCaller { _, _, _ -> CallResult.Ok(me) }).me()

        assertEquals(emptyList<String>(), logs)
    }

    @Test
    fun otherErrors_notRetried() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Failed("http-500") }

        assertEquals(CallResult.Failed("http-500"), library(caller).me())
        assertEquals(1, caller.seen.size)
        assertEquals(emptyList<Long>(), delays)
    }

    @Test
    fun unreadableAnswer_isBadResponse() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(JSONObject("""{"v":1}""")) }

        assertEquals(CallResult.Failed("bad-response"), library(caller).me())
    }

    @Test
    fun playlistTracks_sendsUriAndPaging() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(trackPage) }

        library(caller).playlistTracks("spotify:playlist:fixtureA", offset = 100)

        val (fn, args) = caller.seen.single()
        assertEquals("playlist.tracks", fn)
        assertEquals("spotify:playlist:fixtureA", args.getString("uri"))
        assertEquals(100, args.getInt("offset"))
        assertEquals(100, args.getInt("limit"))
    }

    @Test
    fun likedTracks_sendsPaging() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(trackPage) }

        val r = library(caller).likedTracks(offset = 0, limit = 5)

        val (fn, args) = caller.seen.single()
        assertEquals("liked.tracks", fn)
        assertEquals(0, args.getInt("offset"))
        assertEquals(5, args.getInt("limit"))
        assertEquals("spotify:playlist:x", (r as CallResult.Ok).value.contextUri)
    }

    @Test
    fun play_sendsArgs() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(JSONObject("""{"v":1}""")) }

        val r = library(caller).play("spotify:playlist:fixtureA", "spotify:track:fixtureT1", "fixtureU1", trackIndex = 2, shuffle = true)

        assertEquals(CallResult.Ok(Unit), r)
        val (fn, args) = caller.seen.single()
        assertEquals("player.play", fn)
        assertEquals("spotify:playlist:fixtureA", args.getString("context"))
        assertEquals("spotify:track:fixtureT1", args.getString("track"))
        assertEquals("fixtureU1", args.getString("uid"))
        assertEquals(2, args.getInt("index"))
        assertEquals(true, args.getBoolean("shuffle"))
    }

    @Test
    fun play_leavesOutMissingArgs() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(JSONObject("""{"v":1}""")) }

        library(caller).play("spotify:playlist:fixtureA")

        assertEquals(listOf("context"), caller.seen.single().second.keys().asSequence().toList())
    }

    @Test
    fun play_failure_isReturned() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Failed("no-device") }

        assertEquals(CallResult.Failed("no-device"), library(caller).play("spotify:playlist:fixtureA"))
    }

    // ---- Search, artist, album (M2) ----

    private val searchAnswer = JSONObject("""{"v":1,"query":"fixture","top":null,"tracks":[],"artists":[],"albums":[],"playlists":[]}""")
    private val artistAnswer = JSONObject(
        """{"v":1,"uri":"spotify:artist:a","name":"A","imageUrl":null,"contextUri":"spotify:artist:a","tracksContextUri":"spotify:list:x","tracks":[],"albums":[]}"""
    )

    @Test
    fun search_sendsQueryAndLimit() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(searchAnswer) }
        val r = library(caller).search("fixture") as CallResult.Ok
        assertEquals("search", caller.seen.single().first)
        assertEquals("fixture", caller.seen.single().second.getString("query"))
        assertEquals(10, caller.seen.single().second.getInt("limit"))
        assertEquals("fixture", r.value.query)
    }

    @Test
    fun artist_sendsUri() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(artistAnswer) }
        val r = library(caller).artist("spotify:artist:a") as CallResult.Ok
        assertEquals("artist.overview", caller.seen.single().first)
        assertEquals("spotify:artist:a", caller.seen.single().second.getString("uri"))
        assertEquals("spotify:list:x", r.value.tracksContextUri)
    }

    @Test
    fun albumTracks_sendsUriOffsetLimit() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(trackPage) }
        library(caller).albumTracks("spotify:album:x", 50)
        val (fn, args) = caller.seen.single()
        assertEquals("album.tracks", fn)
        assertEquals("spotify:album:x", args.getString("uri"))
        assertEquals(50, args.getInt("offset"))
        assertEquals(50, args.getInt("limit"))
    }

    @Test
    fun playSong_sendsTrack() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(JSONObject("""{"v":1}""")) }
        val r = library(caller).playSong("spotify:track:fixtureS1")
        assertEquals(CallResult.Ok(Unit), r)
        assertEquals("player.playSong", caller.seen.single().first)
        assertEquals("spotify:track:fixtureS1", caller.seen.single().second.getString("track"))
        assertEquals(1, caller.seen.single().second.length())
    }

    @Test
    fun searchTracks_asksTheBridge() = runTest {
        // M6 "See all songs": the web player's searchTracks, 100 songs a page (recorded 2026-12-10)
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(trackPage) }
        val r = library(caller).searchTracks("fixture words", 100)
        val (fn, args) = caller.seen.single()
        assertEquals("search.tracks", fn)
        assertEquals("fixture words", args.getString("query"))
        assertEquals(100, args.getInt("offset"))
        assertEquals(SpotifyLibrary.SEARCH_SONGS_PAGE, args.getInt("limit"))
        assertEquals(100, SpotifyLibrary.SEARCH_SONGS_PAGE)
        assertEquals(CallResult.Ok(Models.trackPage(trackPage)), r)
    }

    @Test
    fun albumTracks_asksAtMost50() = runTest {
        // the web player asks getAlbum for 50 songs a page; the song list screen asks for 100
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(trackPage) }
        library(caller).albumTracks("spotify:album:x", 0, 100)
        assertEquals(50, caller.seen.single().second.getInt("limit"))
    }

    // ---- Now Playing (M3) ----

    private val ok = JSONObject("""{"v":1}""")

    @Test
    fun seek_sendsMs() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(ok) }
        assertEquals(CallResult.Ok(Unit), library(caller).seek(61_000))
        assertEquals("player.seek", caller.seen[0].first)
        assertEquals(61_000L, caller.seen[0].second.getLong("ms"))
    }

    @Test
    fun setShuffle_sendsOn() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(ok) }
        library(caller).setShuffle(true)
        assertEquals("player.shuffle" to true, caller.seen[0].first to caller.seen[0].second.getBoolean("on"))
    }

    @Test
    fun setRepeat_sendsTheWireName() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(ok) }
        library(caller).setRepeat(Repeat.TRACK)
        assertEquals("player.repeat" to "track", caller.seen[0].first to caller.seen[0].second.getString("mode"))
    }

    @Test
    fun setLiked_sendsUriAndFlag() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(ok) }
        library(caller).setLiked("spotify:track:fixtureNow1", false)
        assertEquals("track.like", caller.seen[0].first)
        assertEquals("spotify:track:fixtureNow1", caller.seen[0].second.getString("uri"))
        assertEquals(false, caller.seen[0].second.getBoolean("liked"))
    }

    @Test
    fun tracksInfo_sendsTheUris() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(JSONObject("""{"v":1,"tracks":[]}""")) }
        library(caller).tracksInfo(listOf("spotify:track:a", "spotify:track:b"))
        assertEquals("tracks.info", caller.seen[0].first)
        assertEquals("""["spotify:track:a","spotify:track:b"]""", caller.seen[0].second.getJSONArray("uris").toString())
    }

    @Test
    fun trackInfo_unknownSong_isNotFound() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(JSONObject("""{"v":1,"tracks":[]}""")) }
        assertEquals(CallResult.Failed("not-found"), library(caller).trackInfo("spotify:track:a"))
    }

    @Test
    fun isLiked_canvas_lyrics_sendTheUri() = runTest {
        val caller = FakeCaller { fn, _, _ ->
            CallResult.Ok(
                when (fn) {
                    "track.liked" -> JSONObject("""{"v":1,"liked":true}""")
                    "track.canvas" -> JSONObject("""{"v":1,"videoUrl":null}""")
                    else -> JSONObject("""{"v":1,"synced":false,"lines":[]}""")
                },
            )
        }
        val lib = library(caller)
        assertEquals(CallResult.Ok(true), lib.isLiked("spotify:track:a"))
        assertEquals(CallResult.Ok(null), lib.canvas("spotify:track:a"))
        assertEquals(CallResult.Ok(null), lib.lyrics("spotify:track:a"))
        assertEquals(listOf("track.liked", "track.canvas", "track.lyrics"), caller.seen.map { it.first })
        caller.seen.forEach { assertEquals("spotify:track:a", it.second.getString("uri")) }
    }

    @Test
    fun playerState_parses() = runTest {
        val caller = FakeCaller { _, _, _ ->
            CallResult.Ok(JSONObject("""{"v":1,"trackUri":null,"shuffle":false,"repeat":"off","context":null,"next":[]}"""))
        }
        assertEquals(CallResult.Ok(PlayerState(null, false, Repeat.OFF, null, emptyList())), library(caller).playerState())
    }

    // ---- M3b: playlists ----

    private fun editableItem(uri: String) = JSONObject().put("kind", "playlist").put("uri", uri).put("name", "P")
        .put("imageUrl", JSONObject.NULL).put("holds", uri.endsWith("1"))

    private fun folderItem(uri: String) = JSONObject().put("kind", "folder").put("uri", uri).put("name", "F")

    private fun editablePage(offset: Int, total: Int, items: List<JSONObject>) = JSONObject()
        .put("v", 1).put("offset", offset).put("total", total).put("next", offset + items.size).put("items", JSONArray(items))

    @Test
    fun editablePlaylists_flattensFoldersOnce() = runTest {
        val f1 = "spotify:user:u:folder:f1"
        val caller = FakeCaller { _, args, _ ->
            CallResult.Ok(
                if (!args.has("folder")) editablePage(0, 3, listOf(editableItem("spotify:playlist:e1"), folderItem(f1), editableItem("spotify:playlist:e2")))
                else editablePage(0, 3, listOf(editableItem("spotify:playlist:e3"), folderItem(f1), editableItem("spotify:playlist:e1"))),
            )
        }

        val r = library(caller).editablePlaylists("spotify:track:t1") as CallResult.Ok

        assertEquals(listOf("spotify:playlist:e1", "spotify:playlist:e3", "spotify:playlist:e2"), r.value.map { it.uri })
        assertEquals(listOf(true, false, false), r.value.map { it.holds })
        assertEquals(1, caller.seen.count { it.second.optString("folder") == f1 })
    }

    @Test
    fun editablePlaylists_pagesToTheEnd() = runTest {
        val caller = FakeCaller { _, args, _ ->
            val offset = args.getInt("offset")
            CallResult.Ok(editablePage(offset, 120, (offset until minOf(offset + 50, 120)).map { editableItem("spotify:playlist:p$it") }))
        }

        val r = library(caller).editablePlaylists("spotify:track:t1") as CallResult.Ok

        assertEquals(listOf(0, 50, 100), caller.seen.map { it.second.getInt("offset") })
        assertEquals(120, r.value.size)
    }

    @Test
    fun editablePlaylists_sendsTheSong() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(editablePage(0, 1, listOf(editableItem("spotify:playlist:e1")))) }

        library(caller).editablePlaylists("spotify:track:t1")

        assertEquals("playlists.editable", caller.seen[0].first)
        assertEquals("spotify:track:t1", caller.seen[0].second.getString("uri"))
        assertEquals(SpotifyLibrary.EDITABLE_PAGE, caller.seen[0].second.getInt("limit"))
    }

    @Test
    fun editablePlaylists_failure_isReturned() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Failed("http-500") }

        assertEquals(CallResult.Failed("http-500"), library(caller).editablePlaylists("spotify:track:t1"))
    }

    @Test
    fun changes_sendTheirArgs() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(JSONObject("""{"v":1}""")) }
        val lib = library(caller)

        lib.setInPlaylist("spotify:playlist:e1", "spotify:track:t1", inIt = true)
        lib.setInPlaylist("spotify:playlist:e1", "spotify:track:t1", inIt = false)
        lib.addToPlaylist("spotify:playlist:e1", "spotify:track:t1")
        lib.addToPlaylist("spotify:playlist:e1", "spotify:track:t1", beforeUid = "u2")

        assertEquals(listOf("playlist.curate", "playlist.curate", "playlist.add", "playlist.add"), caller.seen.map { it.first })
        assertEquals(listOf(true, false), caller.seen.take(2).map { it.second.getBoolean("add") })
        caller.seen.forEach {
            assertEquals("spotify:playlist:e1", it.second.getString("playlist"))
            assertEquals("spotify:track:t1", it.second.getString("uri"))
        }
        assertEquals(false, caller.seen[2].second.has("beforeUid"))
        assertEquals("u2", caller.seen[3].second.getString("beforeUid"))
    }

    @Test
    fun canEdit_sendsThePlaylist() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(JSONObject("""{"v":1,"canEdit":true}""")) }

        assertEquals(CallResult.Ok(true), library(caller).canEdit("spotify:playlist:e1"))
        assertEquals("playlist.canEdit", caller.seen[0].first)
        assertEquals("spotify:playlist:e1", caller.seen[0].second.getString("playlist"))
    }

    @Test
    fun suggestions_sendsSkips() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(JSONObject("""{"v":1,"tracks":[]}""")) }

        assertEquals(CallResult.Ok(emptyList<TrackItem>()), library(caller).suggestions("spotify:playlist:e1", listOf("a", "b")))
        assertEquals("playlist.suggestions", caller.seen[0].first)
        assertEquals("spotify:playlist:e1", caller.seen[0].second.getString("playlist"))
        assertEquals("[\"a\",\"b\"]", caller.seen[0].second.getJSONArray("skip").toString())
    }

    // ---- M4 ----

    @Test
    fun homeTiles_asksTheBridge() = runTest {
        val caller = FakeCaller { _, _, _ ->
            CallResult.Ok(JSONObject("""{"v":1,"tiles":[{"kind":"playlist","uri":"spotify:playlist:p1","name":"Gym","imageUrl":null}]}"""))
        }

        assertEquals(CallResult.Ok(listOf(HomeTile(TileKind.Playlist, "spotify:playlist:p1", "Gym", null))), library(caller).homeTiles())
        assertEquals("home.tiles", caller.seen[0].first)
    }

    // ---- a refused play (2026-12-15) ----
    // Spotify refused every command (404, or 410 "gone") when the page's player never reached its player list (the
    // page loaded just as the internet came back, the old page closed while offline). Only reloading the page helped.
    // A freshly started page is also refused for a few seconds, so the library waits first.

    private var reloads = 0
    private var clock = 0L

    private fun playLibrary(caller: Caller) = SpotifyLibrary(
        caller,
        delayMs = { delays += it; clock += it },
        log = { logs += it },
        clockMs = { clock },
        reloadPlayer = { reloads++ },
    )

    private fun refusedFor(calls: Int, code: String = "http-404") = FakeCaller { _, _, n -> if (n <= calls) CallResult.Failed(code) else CallResult.Ok(ok) }

    @Test
    fun play_refusedForAFewSeconds_waitsWithoutReloading() = runTest {
        val caller = refusedFor(3) // a fresh page
        assertEquals(CallResult.Ok(Unit), playLibrary(caller).play("spotify:playlist:x"))
        assertEquals(0, reloads)
        assertEquals(4, caller.seen.size)
    }

    @Test
    fun play_stillRefused_reloadsThePageOnceAndTriesAgain() = runTest {
        val waits = SpotifyLibrary.REFUSED_WAIT_TRIES
        val caller = refusedFor(1 + waits + 3, "http-410")
        assertEquals(CallResult.Ok(Unit), playLibrary(caller).play("spotify:playlist:x"))
        assertEquals(1, reloads)
        assertEquals(1 + waits + 4, caller.seen.size)
    }

    @Test
    fun play_waitsThroughTheReloadedPageStarting() = runTest {
        val waits = SpotifyLibrary.REFUSED_WAIT_TRIES
        val caller = FakeCaller { _, _, n ->
            when {
                n <= 1 + waits -> CallResult.Failed("http-404")
                n <= 1 + waits + 2 -> CallResult.Failed("no-session") // the new page is loading
                n <= 1 + waits + 4 -> CallResult.Failed("http-404") // its player is registering
                else -> CallResult.Ok(ok)
            }
        }
        assertEquals(CallResult.Ok(Unit), playLibrary(caller).play("spotify:playlist:x"))
        assertEquals(1, reloads)
    }

    @Test
    fun play_refusedEvenAfterTheReload_givesUp() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Failed("http-404") }
        assertEquals(CallResult.Failed("http-404"), playLibrary(caller).play("spotify:playlist:x"))
        assertEquals(1, reloads)
        assertEquals(1 + SpotifyLibrary.REFUSED_WAIT_TRIES + SpotifyLibrary.RELOAD_WAIT_TRIES, caller.seen.size)
    }

    @Test
    fun play_secondRefusalSoonAfter_doesNotReloadAgain() = runTest {
        val lib = playLibrary(FakeCaller { _, _, _ -> CallResult.Failed("http-404") })
        lib.play("spotify:playlist:x")
        lib.play("spotify:playlist:x")
        assertEquals(1, reloads)
    }

    @Test
    fun play_otherErrors_neitherWaitNorReload() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Failed("http-403") }
        assertEquals(CallResult.Failed("http-403"), playLibrary(caller).play("spotify:playlist:x"))
        assertEquals(0, reloads)
        assertEquals(1, caller.seen.size)
    }

    @Test
    fun playSong_refused_alsoReloads() = runTest {
        val caller = refusedFor(1 + SpotifyLibrary.REFUSED_WAIT_TRIES + 1)
        assertEquals(CallResult.Ok(Unit), playLibrary(caller).playSong("spotify:track:t"))
        assertEquals(1, reloads)
    }

    @Test
    fun play_mayReloadFalse_returnsTheRefusalAsItIs() = runTest {
        // the resume after a rebuild has its own wait (retryWhileStarting) and must not reload the fresh page
        val caller = refusedFor(1)
        assertEquals(CallResult.Failed("http-404"), playLibrary(caller).play("spotify:playlist:x", mayReload = false))
        assertEquals(0, reloads)
        assertEquals(1, caller.seen.size)
    }

    @Test
    fun play_reload_isLogged() = runTest {
        playLibrary(refusedFor(1 + SpotifyLibrary.REFUSED_WAIT_TRIES)).play("spotify:playlist:x")
        assert(logs.any { "reloading" in it }) { logs.toString() }
    }

    // ---- seek, shuffle, repeat refused (2026-12-15) ----
    // After the internet dropped or switched networks, Spotify forgot the page's player while it kept playing: seek,
    // shuffle and repeat got 410 even after the transfer. Rebuilding the player and resuming the song repairs it.

    private val rebuilds = mutableListOf<Long?>()

    private fun repairLibrary(caller: Caller) = SpotifyLibrary(
        caller,
        delayMs = { delays += it; clock += it },
        log = { logs += it },
        clockMs = { clock },
        rebuildPlayer = { spot -> rebuilds += spot },
    )

    @Test
    fun seek_refused_rebuildsThePlayerAndResumesAtTheAskedSpot() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Failed("http-410") }
        assertEquals(CallResult.Ok(Unit), repairLibrary(caller).seek(93_000))
        assertEquals(listOf<Long?>(93_000), rebuilds)
        assertEquals(1, caller.seen.size)
    }

    @Test
    fun seek_mayRebuildFalse_returnsTheRefusal() = runTest {
        // the resume after a rebuild seeks too: it must not rebuild again
        val caller = FakeCaller { _, _, _ -> CallResult.Failed("http-404") }
        assertEquals(CallResult.Failed("http-404"), repairLibrary(caller).seek(1_000, mayRebuild = false))
        assertEquals(emptyList<Long?>(), rebuilds)
    }

    @Test
    fun seek_otherErrors_doNotRebuild() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Failed("http-403") }
        assertEquals(CallResult.Failed("http-403"), repairLibrary(caller).seek(1_000))
        assertEquals(emptyList<Long?>(), rebuilds)
    }

    @Test
    fun shuffle_refused_rebuildsThenSendsItAgain() = runTest {
        val caller = FakeCaller { _, _, n ->
            when (n) {
                1 -> CallResult.Failed("http-410")
                2, 3 -> CallResult.Failed("no-device") // the rebuilt page is starting
                4 -> CallResult.Failed("http-404") // its player is registering
                else -> CallResult.Ok(ok)
            }
        }
        assertEquals(CallResult.Ok(Unit), repairLibrary(caller).setShuffle(true))
        assertEquals(listOf<Long?>(null), rebuilds)
        assertEquals(5, caller.seen.size)
        assert(caller.seen.all { it.first == "player.shuffle" && it.second.getBoolean("on") })
    }

    @Test
    fun repeat_refused_rebuildsThenSendsItAgain() = runTest {
        val caller = FakeCaller { _, _, n -> if (n == 1) CallResult.Failed("http-404") else CallResult.Ok(ok) }
        assertEquals(CallResult.Ok(Unit), repairLibrary(caller).setRepeat(Repeat.CONTEXT))
        assertEquals(listOf<Long?>(null), rebuilds)
    }

    @Test
    fun shuffle_stillRefusedAfterTheRebuild_givesUp() = runTest {
        val caller = FakeCaller { _, _, _ -> CallResult.Failed("http-410") }
        assertEquals(CallResult.Failed("http-410"), repairLibrary(caller).setShuffle(false))
        assertEquals(1 + SpotifyLibrary.RELOAD_WAIT_TRIES, caller.seen.size)
    }

    @Test
    fun repair_notAgainWithinTheGap() = runTest {
        val lib = repairLibrary(FakeCaller { _, _, _ -> CallResult.Failed("http-410") })
        lib.seek(1_000)
        assertEquals(CallResult.Failed("http-410"), lib.seek(2_000))
        assertEquals(listOf<Long?>(1_000), rebuilds)
    }

    // ---- review 2026-12-15 ----

    @Test
    fun aNewerPlay_stopsTheOlderPlaysRetries() = runTest {
        // tap A (refused), then B: A kept retrying and could start after B
        val caller = FakeCaller { _, args, _ ->
            if (args.optString("context") == "spotify:playlist:a") CallResult.Failed("http-404") else CallResult.Ok(ok)
        }
        val lib = SpotifyLibrary(caller, delayMs = { delay(it) })
        val first = async { lib.play("spotify:playlist:a") }
        advanceTimeBy(1_500)
        assertEquals(CallResult.Ok(Unit), lib.play("spotify:playlist:b"))
        val triesOfA = caller.seen.count { it.second.optString("context") == "spotify:playlist:a" }
        assertEquals(CallResult.Ok(Unit), first.await()) // nothing to show: the newer play took over
        assertEquals(triesOfA, caller.seen.count { it.second.optString("context") == "spotify:playlist:a" })
    }

    @Test
    fun refusedWait_isAFewTries() {
        // each try already includes the extension's transfer and its 1.5 s wait: 8 tries were about 25 s
        assert(SpotifyLibrary.REFUSED_WAIT_TRIES <= 3)
    }

    @Test
    fun playsStarted_countsThePicksOfASong_notTheResume() = runTest {
        // stress review 2026-12-15: a resume after a rebuild must stop when a song is picked meanwhile
        val lib = SpotifyLibrary(FakeCaller { _, _, _ -> CallResult.Ok(ok) })
        assertEquals(0, lib.playsStarted)
        lib.play("spotify:playlist:a")
        lib.playSong("spotify:track:b")
        assertEquals(2, lib.playsStarted)
        lib.play("spotify:playlist:a", mayReload = false) // the resume's own play
        assertEquals(2, lib.playsStarted)
    }

    @Test
    fun aNewerShuffle_stopsTheOlderOnesRetries() = runTest {
        // the older tap kept re-sending its value for ~20 s while the player was rebuilt, and could win
        var refusing = true
        val caller = FakeCaller { _, _, _ -> if (refusing) CallResult.Failed("http-410") else CallResult.Ok(ok) }
        val lib = SpotifyLibrary(caller, delayMs = { delay(it) }, rebuildPlayer = { })
        val first = async { lib.setShuffle(true) }
        advanceTimeBy(2_500)
        refusing = false
        assertEquals(CallResult.Ok(Unit), lib.setShuffle(false))
        first.await()
        assertEquals(false, caller.seen.last().second.getBoolean("on"))
    }

    // ---- a play Spotify takes but the page never starts (stress test 2026-12-15) ----
    // On a fresh page, Spotify sometimes accepted the play (our page active, "playing" at 0:00) while the page stayed
    // silent with no media session; playing again, the page's own buttons and a reload didn't help: the engine's sound
    // part (the :media process) was stuck, and restarting it did.

    private fun silentLibrary(caller: Caller, startedAnswers: MutableList<Boolean>, reloads: MutableList<Unit>) = SpotifyLibrary(
        caller,
        delayMs = { clock += it },
        log = { logs += it },
        clockMs = { clock },
        restartSound = { reloads += Unit },
        started = { startedAnswers.removeAt(0) },
    )

    @Test
    fun play_takenButSilent_reloadsAndPlaysAgain() = runTest {
        val reloads = mutableListOf<Unit>()
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(ok) }
        val r = silentLibrary(caller, mutableListOf(false, true), reloads).play("spotify:playlist:a")
        assertEquals(CallResult.Ok(Unit), r)
        assertEquals(1, reloads.size)
        assertEquals(2, caller.seen.size)
    }

    @Test
    fun play_thatStarts_isLeftAlone() = runTest {
        val reloads = mutableListOf<Unit>()
        val caller = FakeCaller { _, _, _ -> CallResult.Ok(ok) }
        silentLibrary(caller, mutableListOf(true), reloads).playSong("spotify:track:a")
        assertEquals(0, reloads.size)
        assertEquals(1, caller.seen.size)
    }

    @Test
    fun play_silentAgainSoon_doesNotReloadAgain() = runTest {
        val reloads = mutableListOf<Unit>()
        val lib = silentLibrary(FakeCaller { _, _, _ -> CallResult.Ok(ok) }, mutableListOf(false, false, false), reloads)
        lib.play("spotify:playlist:a")
        lib.play("spotify:playlist:b")
        assertEquals(1, reloads.size)
    }
}
