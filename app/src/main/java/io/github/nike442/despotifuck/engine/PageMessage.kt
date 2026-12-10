package io.github.nike442.despotifuck.engine

import org.json.JSONObject

/** Messages from the built-in extension (assets/dsf-ext/background.js) and, later, the page adapter. */
sealed interface PageMessage {
    data class State(
        val title: String,
        val artist: String,
        val album: String,
        val artUrl: String?,
        val playing: Boolean,
        val positionMs: Long,
        val durationMs: Long,
        val isAd: Boolean,
    ) : PageMessage

    data class Auth(val loggedIn: Boolean) : PageMessage

    data class Log(val msg: String) : PageMessage

    /** The extension cancelled an ad/tracking request. */
    data class Blocked(val url: String) : PageMessage

    /** A raw API request or answer recorded during an API trace (DebugCommand.TraceApi). */
    data class Dump(val name: String, val body: String) : PageMessage

    /** The page named the song it's playing (its own request for that song's details); never logged. */
    data class Track(val uri: String) : PageMessage

    /** The answer to a {cmd:"call"} (spotify.SpotifyCalls): [data] is the answer's JSON, or [error] is set. */
    data class Result(val id: Int, val data: String?, val error: String?) : PageMessage
}

object PageMessageParser {
    private const val VERSION = 1
    private const val TRACK_PREFIX = "spotify:track:"

    /** For the log, a message [parse] couldn't read: its type and length only (results carry titles). */
    fun describeUnreadable(json: String): String {
        val type = runCatching { JSONObject(json).optString("type") }.getOrNull()
            ?.takeIf { it.matches(Regex("[a-z-]{1,20}")) } ?: "?"
        return "type=$type length=${json.length}"
    }

    /** Returns null for anything malformed, unknown or from another protocol version. */
    fun parse(json: String): PageMessage? = try {
        val o = JSONObject(json)
        if (o.getInt("v") != VERSION) {
            null
        } else {
            when (o.getString("type")) {
                "state" -> PageMessage.State(
                    title = o.getString("title"),
                    artist = o.getString("artist"),
                    album = o.getString("album"),
                    artUrl = if (o.isNull("artUrl")) null else o.getString("artUrl"),
                    playing = o.getBoolean("playing"),
                    positionMs = o.getLong("positionMs"),
                    durationMs = o.getLong("durationMs"),
                    isAd = o.getBoolean("isAd"),
                )
                "auth" -> PageMessage.Auth(o.getBoolean("loggedIn"))
                "log" -> PageMessage.Log(o.getString("msg"))
                "blocked" -> PageMessage.Blocked(o.getString("url"))
                "dump" -> PageMessage.Dump(o.getString("name"), o.getString("body"))
                "track" -> o.getString("uri")
                    .takeIf { it.startsWith(TRACK_PREFIX) && it.length > TRACK_PREFIX.length }
                    ?.let { PageMessage.Track(it) }
                "result" -> {
                    val id = o.getInt("id")
                    if (o.getBoolean("ok")) PageMessage.Result(id, o.get("data").toString(), null)
                    else PageMessage.Result(id, null, o.getString("error"))
                }
                else -> null
            }
        }
    } catch (e: Exception) {
        null
    }
}
