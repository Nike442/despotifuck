package io.github.nike442.despotifuck.lyrics

import io.github.nike442.despotifuck.spotify.TrackInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class HttpAnswer(val status: Int, val body: String)

/**
 * LRCLIB (lrclib.net), a free, open lyrics library. It gets only the song's title, first artist, album and length;
 * nothing about it is logged.
 */
object LrcLib {
    private const val BASE = "https://lrclib.net/api/get"
    private const val TIMEOUT_MS = 10_000

    fun url(info: TrackInfo): String {
        val seconds = Math.round(info.durationMs / 1000.0)
        return BASE +
            "?track_name=" + enc(info.title) +
            "&artist_name=" + enc(info.artists.firstOrNull()?.name ?: "") +
            "&album_name=" + enc(info.album.name) +
            "&duration=" + seconds
    }

    /** An LRCLIB answer → timed lyrics if it has them, else plain ones; instrumental or empty → null. */
    fun read(json: String): LyricsText? = try {
        val o = JSONObject(json)
        if (o.optBoolean("instrumental", false)) {
            null
        } else {
            o.text("syncedLyrics")?.let { Lrc.parse(it) }?.takeIf { it.synced }
                ?: o.text("plainLyrics")?.let { Lrc.parse(it) }
        }
    } catch (e: JSONException) {
        null
    }

    suspend fun fetch(info: TrackInfo, get: suspend (String) -> HttpAnswer? = ::httpGet): LyricsText? {
        val answer = get(url(info)) ?: return null
        return if (answer.status == 200) read(answer.body) else null
    }

    private fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    /** A plain GET; null on a network error. */
    private suspend fun httpGet(url: String): HttpAnswer? = withContext(Dispatchers.IO) {
        try {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = TIMEOUT_MS
                c.readTimeout = TIMEOUT_MS
                c.setRequestProperty("User-Agent", "DSF-lyrics")
                val status = c.responseCode
                val stream = if (status in 200..299) c.inputStream else c.errorStream
                HttpAnswer(status, stream?.bufferedReader()?.use { it.readText() } ?: "")
            } finally {
                c.disconnect()
            }
        } catch (e: IOException) {
            null
        }
    }
}
