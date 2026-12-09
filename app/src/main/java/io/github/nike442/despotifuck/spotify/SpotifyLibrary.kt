package io.github.nike442.despotifuck.spotify

import kotlinx.coroutines.delay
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
