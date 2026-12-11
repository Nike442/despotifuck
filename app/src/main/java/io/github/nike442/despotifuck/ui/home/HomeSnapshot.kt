package io.github.nike442.despotifuck.ui.home

import io.github.nike442.despotifuck.spotify.HomeTile
import io.github.nike442.despotifuck.spotify.PlaylistSummary
import io.github.nike442.despotifuck.spotify.TileKind
import org.json.JSONArray
import org.json.JSONObject

/** The last Home Spotify gave (tiles and playlists), kept on the phone so Home can show at once. Never sent anywhere. */
data class HomeSnapshot(val tiles: List<HomeTile>, val playlists: List<PlaylistSummary>) {
    fun toJson(): String = JSONObject()
        .put("v", VERSION)
        .put("tiles", JSONArray(tiles.map { JSONObject().put("kind", it.kind.name).put("uri", it.uri).put("name", it.name).put("imageUrl", it.imageUrl ?: JSONObject.NULL) }))
        .put("playlists", JSONArray(playlists.map { JSONObject().put("uri", it.uri).put("name", it.name).put("owner", it.owner).put("imageUrl", it.imageUrl ?: JSONObject.NULL) }))
        .toString()

    companion object {
        private const val VERSION = 1

        /** Null when there is none, or it is damaged or from another format. */
        fun fromJson(s: String?): HomeSnapshot? = try {
            val o = JSONObject(s ?: "")
            if (o.getInt("v") != VERSION) {
                null
            } else {
                HomeSnapshot(
                    o.getJSONArray("tiles").list { HomeTile(TileKind.valueOf(it.getString("kind")), it.getString("uri"), it.getString("name"), it.nullable("imageUrl")) },
                    o.getJSONArray("playlists").list { PlaylistSummary(it.getString("uri"), it.getString("name"), it.getString("owner"), it.nullable("imageUrl")) },
                )
            }
        } catch (e: Exception) {
            null
        }

        private fun <T> JSONArray.list(read: (JSONObject) -> T): List<T> = (0 until length()).map { read(getJSONObject(it)) }

        private fun JSONObject.nullable(key: String): String? = if (isNull(key)) null else getString(key)
    }
}
