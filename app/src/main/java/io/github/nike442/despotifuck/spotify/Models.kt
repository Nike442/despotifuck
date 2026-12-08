package io.github.nike442.despotifuck.spotify

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class Me(val userId: String, val name: String)

data class PlaylistSummary(val uri: String, val name: String, val owner: String, val imageUrl: String?)

data class TrackItem(
    val uri: String,
    val uid: String?,
    val title: String,
    val artists: List<String>,
    val album: String,
    val imageUrl: String?,
    val durationMs: Long,
    val playable: Boolean,
)

data class PlaylistHeader(val name: String, val owner: String, val imageUrl: String?)

/** One page of a list; [next] is where the following page starts (offset + every item Spotify sent, kept or not). */
data class Page<T>(val offset: Int, val total: Int, val items: List<T>, val next: Int)

/** One page of songs; [contextUri] is what the player plays them as. [header] is null for Liked Songs. */
data class TrackPage(val page: Page<TrackItem>, val contextUri: String, val header: PlaylistHeader?)

/** Reads the extension's normalized answers (schema v1, see assets/dsf-ext/normalize.js). */
object Models {
    private const val VERSION = 1

    fun me(o: JSONObject): Me = read(o) { Me(it.getString("userId"), it.getString("name")) }

    fun playlistPage(o: JSONObject): Page<PlaylistSummary> = read(o) {
        page(it) { p -> PlaylistSummary(p.getString("uri"), p.getString("name"), p.getString("owner"), p.stringOrNull("imageUrl")) }
    }

    fun trackPage(o: JSONObject): TrackPage = read(o) {
        val header = if (it.isNull("header")) null else it.getJSONObject("header").let { h ->
            PlaylistHeader(h.getString("name"), h.getString("owner"), h.stringOrNull("imageUrl"))
        }
        TrackPage(page(it, ::track), it.getString("contextUri"), header)
    }

    private fun track(t: JSONObject) = TrackItem(
        uri = t.getString("uri"),
        uid = t.stringOrNull("uid"),
        title = t.getString("title"),
        artists = t.getJSONArray("artists").strings(),
        album = t.getString("album"),
        imageUrl = t.stringOrNull("imageUrl"),
        durationMs = t.getLong("durationMs"),
        playable = t.getBoolean("playable"),
    )

    private fun <T> page(o: JSONObject, item: (JSONObject) -> T): Page<T> {
        val items = o.getJSONArray("items")
        return Page(o.getInt("offset"), o.getInt("total"), List(items.length()) { item(items.getJSONObject(it)) }, o.getInt("next"))
    }

    private fun JSONObject.stringOrNull(key: String): String? = if (isNull(key)) null else getString(key)

    private fun JSONArray.strings(): List<String> = List(length()) { getString(it) }

    private fun <T> read(o: JSONObject, parse: (JSONObject) -> T): T {
        try {
            require(o.getInt("v") == VERSION) { "unsupported answer version ${o.opt("v")}" }
            return parse(o)
        } catch (e: JSONException) {
            throw IllegalArgumentException("unexpected answer: ${e.message}", e)
        }
    }
}
