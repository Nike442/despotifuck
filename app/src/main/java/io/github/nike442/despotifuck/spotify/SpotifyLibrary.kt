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
) {
    suspend fun me(): CallResult<Me> = get("me", JSONObject(), Models::me)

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

    suspend fun artist(uri: String): CallResult<ArtistPage> = get("artist.overview", JSONObject().put("uri", uri), Models::artist)

    /** One page of an album's songs: at most [ALBUM_PAGE] (what the web player asks; the list screen asks for more). */
    suspend fun albumTracks(uri: String, offset: Int, limit: Int = ALBUM_PAGE): CallResult<TrackPage> =
        get("album.tracks", JSONObject().put("uri", uri).put("offset", offset).put("limit", limit.coerceAtMost(ALBUM_PAGE)), Models::trackPage)

    /** Plays one song on its own (how Spotify plays a song picked in search); autoplay carries on after it. */
    suspend fun playSong(trackUri: String): CallResult<Unit> = get("player.playSong", JSONObject().put("track", trackUri)) { }

    /**
     * Plays [contextUri] (a playlist, or Liked Songs as given in its [TrackPage.contextUri]), from [trackUri] when
     * given. [shuffle] true/false sets shuffle first; null leaves it as it is.
     */
    suspend fun play(
        contextUri: String,
        trackUri: String? = null,
        trackUid: String? = null,
        trackIndex: Int? = null,
        shuffle: Boolean? = null,
    ): CallResult<Unit> {
        val args = JSONObject().put("context", contextUri)
        trackUri?.let { args.put("track", it) }
        trackUid?.let { args.put("uid", it) }
        trackIndex?.let { args.put("index", it) }
        shuffle?.let { args.put("shuffle", it) }
        return get("player.play", args) { }
    }

    // ---- Now Playing (M3) ----

    /** Shuffle, repeat, what's playing from and the songs coming next, as Spotify's servers see it. */
    suspend fun playerState(): CallResult<PlayerState> = get("player.state", JSONObject(), Models::playerState)

    suspend fun seek(positionMs: Long): CallResult<Unit> = get("player.seek", JSONObject().put("ms", positionMs)) { }

    suspend fun setShuffle(on: Boolean): CallResult<Unit> = get("player.shuffle", JSONObject().put("on", on)) { }

    suspend fun setRepeat(mode: Repeat): CallResult<Unit> = get("player.repeat", JSONObject().put("mode", mode.wire)) { }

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
        const val PLAYLIST_PAGE = 50
        const val SEARCH_LIMIT = 10
        const val ALBUM_PAGE = 50
        private const val AUTH_EXPIRED = "http-401"
        private const val AUTH_RETRY_DELAY_MS = 2_000L
    }
}
