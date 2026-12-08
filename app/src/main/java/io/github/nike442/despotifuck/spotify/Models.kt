package io.github.nike442.despotifuck.spotify

import org.json.JSONException
import org.json.JSONObject

data class Me(val userId: String, val name: String)

/** Reads the extension's normalized answers (schema v1, see assets/dsf-ext/normalize.js). */
object Models {
    private const val VERSION = 1

    fun me(o: JSONObject): Me = read(o) { Me(it.getString("userId"), it.getString("name")) }

    private fun <T> read(o: JSONObject, parse: (JSONObject) -> T): T {
        try {
            require(o.getInt("v") == VERSION) { "unsupported answer version ${o.opt("v")}" }
            return parse(o)
        } catch (e: JSONException) {
            throw IllegalArgumentException("unexpected answer: ${e.message}", e)
        }
    }
}
