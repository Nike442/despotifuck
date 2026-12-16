package io.github.nike442.despotifuck.spotify

import io.github.nike442.despotifuck.lyrics.LyricsText
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/**
 * The user's Spotify library, read through the built-in extension (see [SpotifyCalls]).
 * A call that fails with http-401 (the page's token just expired) is retried once, 2 s later, after the page has
 * had time to refresh it; other errors are returned as they are.
 */
class SpotifyLibrary(
    private val caller: Caller,
    private val delayMs: suspend (Long) -> Unit = { delay(it) },
    /** Diagnostics: function names, error codes and timings only. */
    private val log: (String) -> Unit = {},
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000 },
    /** Reloads Spotify's page so its player registers again (a refused play, see [playing]); null = never. */
    private val reloadPlayer: (suspend () -> Unit)? = null,
    /**
     * Rebuilds the player and plays the song again (at the given spot, else where it was) if it was playing: Spotify
     * forgot the page's player (a refused seek, shuffle or repeat, see [repaired]); null = never.
     */
    private val rebuildPlayer: (suspend (Long?) -> Unit)? = null,
    /**
     * Waits a little for the page to start the music after Spotify took a play; false = it stayed silent (see
     * [playing]); null = don't check.
     */
    private val started: (suspend () -> Boolean)? = null,
    /** Restarts the engine's sound part (the :media process): a play taken but silent (see [playing]); null = never. */
    private val restartSound: (suspend () -> Unit)? = null,
) {
    private var lastReloadMs: Long? = null
    private var newestPlay = 0
    private val newestCommand = HashMap<String, Int>()

    /** How many times a song was picked (not counting a resume's play): a resume stops when this changes. */
    val playsStarted: Int get() = newestPlay

    suspend fun me(): CallResult<Me> = get("me", JSONObject(), Models::me)

    /** M4: the tiles at the top of Spotify's own Home. */
    suspend fun homeTiles(): CallResult<List<HomeTile>> = get("home.tiles", JSONObject(), Models::homeTiles)

    /** Every playlist in the library (folders flattened), asked for [PLAYLIST_PAGE] at a time. */
    suspend fun playlists(): CallResult<List<PlaylistSummary>> {
        val all = mutableListOf<PlaylistSummary>()
        var offset = 0
        while (true) {
            val args = JSONObject().put("offset", offset).put("limit", PLAYLIST_PAGE)
            val page = when (val r = get("library.playlists", args, Models::playlistPage)) {
                is CallResult.Ok -> r.value
                is CallResult.Failed -> return r
            }
            all += page.items
            if (page.next <= offset || page.next >= page.total) return CallResult.Ok(all) // nothing sent, or done
            offset = page.next
        }
    }

    suspend fun playlistTracks(uri: String, offset: Int, limit: Int = 100): CallResult<TrackPage> =
        get("playlist.tracks", JSONObject().put("uri", uri).put("offset", offset).put("limit", limit), Models::trackPage)

    suspend fun likedTracks(offset: Int, limit: Int = 100): CallResult<TrackPage> =
        get("liked.tracks", JSONObject().put("offset", offset).put("limit", limit), Models::trackPage)

    /** Search: top result, songs, artists, albums and playlists for [query] (never logged). */
    suspend fun search(query: String, limit: Int = SEARCH_LIMIT): CallResult<SearchResults> =
        get("search", JSONObject().put("query", query).put("limit", limit), Models::search)

    /** One page of every song for [query] (M6 "See all songs"; Spotify counts at most 1000). */
    suspend fun searchTracks(query: String, offset: Int, limit: Int = SEARCH_SONGS_PAGE): CallResult<TrackPage> =
        get("search.tracks", JSONObject().put("query", query).put("offset", offset).put("limit", limit), Models::trackPage)

    suspend fun artist(uri: String): CallResult<ArtistPage> = get("artist.overview", JSONObject().put("uri", uri), Models::artist)

    /** One page of an album's songs: at most [ALBUM_PAGE] (what the web player asks; the list screen asks for more). */
    suspend fun albumTracks(uri: String, offset: Int, limit: Int = ALBUM_PAGE): CallResult<TrackPage> =
        get("album.tracks", JSONObject().put("uri", uri).put("offset", offset).put("limit", limit.coerceAtMost(ALBUM_PAGE)), Models::trackPage)

    /** Plays one song on its own (how Spotify plays a song picked in search); autoplay carries on after it. */
    suspend fun playSong(trackUri: String): CallResult<Unit> = playing("player.playSong", JSONObject().put("track", trackUri))

    /**
     * Plays [contextUri] (a playlist, or Liked Songs as given in its [TrackPage.contextUri]), from [trackUri] when
     * given. [shuffle] true/false sets shuffle first; null leaves it as it is. [mayReload] false: a refusal comes
     * back as it is (the resume after a rebuild waits on its own).
     */
    suspend fun play(
        contextUri: String,
        trackUri: String? = null,
        trackUid: String? = null,
        trackIndex: Int? = null,
        shuffle: Boolean? = null,
        mayReload: Boolean = true,
    ): CallResult<Unit> {
        val args = JSONObject().put("context", contextUri)
        trackUri?.let { args.put("track", it) }
        trackUid?.let { args.put("uid", it) }
        trackIndex?.let { args.put("index", it) }
        shuffle?.let { args.put("shuffle", it) }
        return if (mayReload) playing("player.play", args) else get("player.play", args) { }
    }

    /**
     * A play that Spotify refuses (404, or 410 "gone"; found 2026-12-15) is tried again for up to
     * [REFUSED_WAIT_TRIES] s: a freshly started page is refused for a few seconds. Still refused, the page's player
     * never reached Spotify's player list (it loaded just as the internet came back): the page is reloaded once (not
     * again within [RELOAD_GAP_MS]) and the play tried for up to [RELOAD_WAIT_TRIES] s while the new page starts.
     * A newer play stops an older one's tries (it could start after the newer song); the older one then gives Ok,
     * as there is nothing to show for it.
     */
    private suspend fun playing(fn: String, args: JSONObject): CallResult<Unit> {
        val mine = ++newestPlay
        val overtaken = { newestPlay != mine }
        var r = get(fn, args) { }
        var tries = 0
        while (refused(r) && tries < REFUSED_WAIT_TRIES) {
            delayMs(RETRY_PAUSE_MS)
            if (overtaken()) return CallResult.Ok(Unit)
            r = get(fn, args) { }
            tries++
        }
        // stress test 2026-12-15: Spotify sometimes took the play ("playing" at 0:00 on our page) while the page stayed
        // silent; playing again, the page's own buttons and a reload didn't help: the engine's sound part was stuck
        val silent = r is CallResult.Ok && started?.invoke() == false
        if (!refused(r) && !silent) return r
        if (overtaken()) return CallResult.Ok(Unit)
        val reload = if (silent) restartSound else reloadPlayer
        val last = lastReloadMs
        if (reload == null || (last != null && clockMs() - last < RELOAD_GAP_MS)) return r
        lastReloadMs = clockMs()
        log(
            if (silent) "diag: Spotify took $fn but the page stayed silent: restarting the engine's sound part, then trying again"
            else "diag: Spotify still refuses the player: reloading its page, then trying $fn again",
        )
        reload()
        repeat(RELOAD_WAIT_TRIES) {
            delayMs(RETRY_PAUSE_MS)
            if (overtaken()) return CallResult.Ok(Unit)
            r = get(fn, args) { }
            if (r !is CallResult.Failed || r.error !in AFTER_RELOAD) return r
        }
        return r
    }

    private fun refused(r: CallResult<*>) = r is CallResult.Failed && r.error in REFUSED

    // ---- Now Playing (M3) ----

    /** Shuffle, repeat, what's playing from and the songs coming next, as Spotify's servers see it. */
    suspend fun playerState(): CallResult<PlayerState> = get("player.state", JSONObject(), Models::playerState)

    /** [mayRebuild] false: the resume after a rebuild, which must not start another one. */
    suspend fun seek(positionMs: Long, mayRebuild: Boolean = true): CallResult<Unit> {
        val r = get("player.seek", JSONObject().put("ms", positionMs)) { }
        if (!mayRebuild || !refused(r)) return r
        // the rebuilt player starts the song at the asked spot itself
        return if (repair("player.seek", positionMs)) CallResult.Ok(Unit) else r
    }

    suspend fun setShuffle(on: Boolean): CallResult<Unit> = repaired("player.shuffle", JSONObject().put("on", on))

    suspend fun setRepeat(mode: Repeat): CallResult<Unit> = repaired("player.repeat", JSONObject().put("mode", mode.wire))

    /**
     * After the internet dropped or switched networks, Spotify can forget the page's player while it keeps playing
     * (2026-12-15): commands get 404/410 even after the extension's transfer. The player is rebuilt (see [repair]) and
     * the command sent again for up to [RELOAD_WAIT_TRIES] s while the new page starts.
     */
    private suspend fun repaired(fn: String, args: JSONObject): CallResult<Unit> {
        // a newer tap of the same control stops this one's tries (its old value could win; stress review 2026-12-15)
        val mine = (newestCommand[fn] ?: 0) + 1
        newestCommand[fn] = mine
        var r = get(fn, args) { }
        if (!refused(r) || !repair(fn, null)) return r
        repeat(RELOAD_WAIT_TRIES) {
            delayMs(RETRY_PAUSE_MS)
            if (newestCommand[fn] != mine) return r
            r = get(fn, args) { }
            if (r !is CallResult.Failed || r.error !in AFTER_RELOAD) return r
        }
        return r
    }

    /** Rebuilds the player unless there is no rebuilder or one ran (or a page reload) within [RELOAD_GAP_MS]. */
    private suspend fun repair(fn: String, spotMs: Long?): Boolean {
        val rebuild = rebuildPlayer ?: return false
        val last = lastReloadMs
        if (last != null && clockMs() - last < RELOAD_GAP_MS) return false
        lastReloadMs = clockMs()
        log("diag: Spotify forgot the player ($fn refused): rebuilding it")
        rebuild(spotMs)
        return true
    }

    /** Names, artists, album and cover of up to 50 songs. */
    suspend fun tracksInfo(uris: List<String>): CallResult<List<TrackInfo>> =
        get("tracks.info", JSONObject().put("uris", JSONArray(uris)), Models::tracksInfo)

    /** One song's details; "not-found" when Spotify doesn't know it. */
    suspend fun trackInfo(uri: String): CallResult<TrackInfo> = when (val r = tracksInfo(listOf(uri))) {
        is CallResult.Ok -> r.value.firstOrNull()?.let { CallResult.Ok(it) } ?: CallResult.Failed("not-found")
        is CallResult.Failed -> r
    }

    suspend fun isLiked(uri: String): CallResult<Boolean> = get("track.liked", JSONObject().put("uri", uri), Models::saved)

    /** The one change to the account: puts the song in Liked Songs ([liked] true) or takes it out. */
    suspend fun setLiked(uri: String, liked: Boolean): CallResult<Unit> =
        get("track.like", JSONObject().put("uri", uri).put("liked", liked)) { }

    /**
     * M3b. The playlists Niko can change, each saying whether it holds [songUri] (Spotify lists them only for a
     * song). Folders' playlists take the folder's place, at most [FOLDER_DEPTH] levels deep; each folder is asked for
     * once and each playlist kept once. The first failure is returned.
     */
    suspend fun editablePlaylists(songUri: String): CallResult<List<EditablePlaylist>> {
        val found = LinkedHashMap<String, EditablePlaylist>()
        val folders = mutableSetOf<String>()
        return editableLevel(songUri, null, 0, found, folders) ?: CallResult.Ok(found.values.toList())
    }

    private suspend fun editableLevel(
        songUri: String,
        folder: String?,
        depth: Int,
        found: MutableMap<String, EditablePlaylist>,
        folders: MutableSet<String>,
    ): CallResult.Failed? {
        var offset = 0
        while (true) {
            val args = JSONObject().put("uri", songUri).put("offset", offset).put("limit", EDITABLE_PAGE)
            if (folder != null) args.put("folder", folder)
            val page = when (val r = get("playlists.editable", args, Models::editablePage)) {
                is CallResult.Ok -> r.value
                is CallResult.Failed -> return r
            }
            for (e in page.items) {
                if (!e.folder) {
                    found.putIfAbsent(e.uri, EditablePlaylist(e.uri, e.name, e.imageUrl, e.holds))
                } else if (depth < FOLDER_DEPTH && folders.add(e.uri)) {
                    editableLevel(songUri, e.uri, depth + 1, found, folders)?.let { return it }
                }
            }
            if (page.next <= offset || page.next >= page.total) return null // nothing sent, or done
            offset = page.next
        }
    }

    /** M3b. Whether Niko may add and remove songs in the playlist (his own and collaborative ones). */
    suspend fun canEdit(playlistUri: String): CallResult<Boolean> =
        get("playlist.canEdit", JSONObject().put("playlist", playlistUri), Models::canEdit)

    /** M3b. Puts the song in the playlist ([inIt] true) or takes every copy out, as Spotify's own page does. */
    suspend fun setInPlaylist(playlistUri: String, trackUri: String, inIt: Boolean): CallResult<Unit> =
        get("playlist.curate", JSONObject().put("playlist", playlistUri).put("uri", trackUri).put("add", inIt)) { }

    /** M3b. Adds the song before the row [beforeUid], or at the end. */
    suspend fun addToPlaylist(playlistUri: String, trackUri: String, beforeUid: String? = null): CallResult<Unit> {
        val args = JSONObject().put("playlist", playlistUri).put("uri", trackUri)
        if (beforeUid != null) args.put("beforeUid", beforeUid)
        return get("playlist.add", args) { }
    }

    /** M3b. Spotify's suggestions for the playlist, without the songs in [skipIds] (Refresh). */
    suspend fun suggestions(playlistUri: String, skipIds: List<String>): CallResult<List<TrackItem>> =
        get("playlist.suggestions", JSONObject().put("playlist", playlistUri).put("skip", JSONArray(skipIds)), Models::suggestions)

    /** The song's moving video (a short looping MP4), or null when it has none. */
    suspend fun canvas(uri: String): CallResult<String?> = get("track.canvas", JSONObject().put("uri", uri), Models::canvas)

    /** Spotify's lyrics for the song, or null when it has none. */
    suspend fun lyrics(uri: String): CallResult<LyricsText?> = get("track.lyrics", JSONObject().put("uri", uri), Models::lyrics)

    private suspend fun <T> get(fn: String, args: JSONObject, parse: (JSONObject) -> T): CallResult<T> {
        val started = clockMs()
        var r = caller.call(fn, args)
        if (r is CallResult.Failed && r.error == AUTH_EXPIRED) {
            log("diag: call $fn got $AUTH_EXPIRED, retrying in ${AUTH_RETRY_DELAY_MS / 1_000}s")
            delayMs(AUTH_RETRY_DELAY_MS)
            r = caller.call(fn, args)
        }
        val result: CallResult<T> = when (r) {
            is CallResult.Failed -> r
            is CallResult.Ok -> try {
                CallResult.Ok(parse(r.value))
            } catch (e: IllegalArgumentException) {
                CallResult.Failed("bad-response")
            }
        }
        if (result is CallResult.Failed) log("diag: call $fn failed ${result.error} ${clockMs() - started}ms")
        return result
    }

    companion object {
        /** A refused play: up to this many more tries, [RETRY_PAUSE_MS] apart, before reloading the page. */
        /** Each try already includes the extension's transfer and its wait (~2.5 s; review 2026-12-15). */
        const val REFUSED_WAIT_TRIES = 3
        /** After the reload: up to this many tries while the new page starts and registers its player. */
        const val RELOAD_WAIT_TRIES = 20
        const val RELOAD_GAP_MS = 60_000L
        private const val RETRY_PAUSE_MS = 1_000L
        private val REFUSED = setOf("http-404", "http-410")
        private val AFTER_RELOAD = REFUSED + setOf("no-session", "no-bridge", "no-device")
        const val PLAYLIST_PAGE = 50
        const val SEARCH_LIMIT = 10
        const val SEARCH_SONGS_PAGE = 100
        const val ALBUM_PAGE = 50
        const val EDITABLE_PAGE = 50
        const val FOLDER_DEPTH = 3
        private const val AUTH_EXPIRED = "http-401"
        private const val AUTH_RETRY_DELAY_MS = 2_000L
    }
}
