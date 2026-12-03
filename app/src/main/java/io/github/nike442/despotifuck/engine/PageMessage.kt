package io.github.nike442.despotifuck.engine

import org.json.JSONObject

/** Messages posted by adapter.js (see the header comment in assets/adapter.js). */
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
}

object PageMessageParser {
    private const val VERSION = 1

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
                else -> null
            }
        }
    } catch (e: Exception) {
        null
    }
}
