package io.github.nike442.despotifuck.spotify

import io.github.nike442.despotifuck.lyrics.LyricLine
import io.github.nike442.despotifuck.lyrics.LyricsText
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class Me(val userId: String, val name: String, val imageUrl: String? = null)

/** M4: the kinds of Spotify's Home tiles the app can open. */
enum class TileKind { Playlist, Album, Artist, Liked }

/** One of Spotify's Home tiles (the top of its Home). */
data class HomeTile(val kind: TileKind, val uri: String, val name: String, val imageUrl: String?)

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

data class ArtistSummary(val uri: String, val name: String, val imageUrl: String?)

data class AlbumSummary(val uri: String, val name: String, val artists: List<String>, val year: Int?, val imageUrl: String?)

/** The search's top result: one of the four kinds the app shows. */
sealed interface TopResult {
    data class Song(val track: TrackItem) : TopResult
    data class Artist(val artist: ArtistSummary) : TopResult
    data class Album(val album: AlbumSummary) : TopResult
    data class Playlist(val playlist: PlaylistSummary) : TopResult
}

/** Search results for [query] (the words sent, so an older answer can be told apart from the newest). */
data class SearchResults(
    val query: String,
    val top: TopResult?,
    val tracks: List<TrackItem>,
    val artists: List<ArtistSummary>,
    val albums: List<AlbumSummary>,
    val playlists: List<PlaylistSummary>,
    /** How many songs Spotify found; null when it didn't say. */
    val tracksTotal: Int? = null,
) {
    /** "See all songs" shows only when there are more songs than these (without a total: when the list is full). */
    val hasMoreSongs: Boolean get() = tracksTotal?.let { it > tracks.size } ?: (tracks.size >= SpotifyLibrary.SEARCH_LIMIT)
}

/**
 * An artist page. Play/Shuffle play [contextUri]; a popular song plays in [tracksContextUri] (the page's own list
 * of popular songs) at its position.
 */
data class ArtistPage(
    val uri: String,
    val name: String,
    val imageUrl: String?,
    val contextUri: String,
    val tracksContextUri: String,
    val tracks: List<TrackItem>,
    val albums: List<AlbumSummary>,
)

/** Spotify's repeat setting; [next] is the order the repeat button cycles through. */
enum class Repeat(val wire: String) {
    OFF("off"),
    CONTEXT("context"),
    TRACK("track");

    fun next(): Repeat = when (this) {
        OFF -> CONTEXT
        CONTEXT -> TRACK
        TRACK -> OFF
    }

    companion object {
        fun of(wire: String): Repeat = entries.firstOrNull { it.wire == wire } ?: throw IllegalArgumentException("unknown repeat $wire")
    }
}

/** What's playing from: [kind] is playlist, album, artist, liked, track or other; [name] when Spotify gives one. */
data class PlayingContext(val uri: String, val kind: String, val name: String?)

/** The player as Spotify's servers see it. [next]: the songs coming up (ids only; [SpotifyLibrary.tracksInfo] names them). */
data class PlayerState(
    val trackUri: String?,
    val shuffle: Boolean,
    val repeat: Repeat,
    val context: PlayingContext?,
    val next: List<String>,
    /** The reported song's title, to check it's the song Gecko is playing (see SongPick). */
    val trackTitle: String? = null,
)

data class NamedUri(val uri: String, val name: String)

/** A song's details, exact by its id. */
data class TrackInfo(
    val uri: String,
    val title: String,
    val artists: List<NamedUri>,
    val album: NamedUri,
    val imageUrl: String?,
    val durationMs: Long,
)

/** M3b: one of the playlists Niko can change; [holds]: whether it holds the song asked about. */
data class EditablePlaylist(val uri: String, val name: String, val imageUrl: String?, val holds: Boolean?)

/** One row of Spotify's editable list: a playlist, or a [folder] of them (a folder has no picture and no tick). */
data class EditableEntry(val uri: String, val name: String, val imageUrl: String?, val folder: Boolean, val holds: Boolean?)

/** Reads the extension's normalized answers (schema v1, see assets/dsf-ext/normalize.js). */
object Models {
    private const val VERSION = 1

    fun me(o: JSONObject): Me = read(o) { Me(it.getString("userId"), it.getString("name"), it.stringOrNull("imageUrl")) }

    /** Spotify's Home tiles; a kind this app doesn't know is left out. */
    fun homeTiles(o: JSONObject): List<HomeTile> = read(o) { r ->
        r.getJSONArray("tiles").objects { t ->
            tileKind(t.getString("kind"))?.let { HomeTile(it, t.getString("uri"), t.optString("name"), t.stringOrNull("imageUrl")) }
        }.filterNotNull()
    }

    private fun tileKind(wire: String): TileKind? = when (wire) {
        "playlist" -> TileKind.Playlist
        "album" -> TileKind.Album
        "artist" -> TileKind.Artist
        "liked" -> TileKind.Liked
        else -> null
    }

    fun playlistPage(o: JSONObject): Page<PlaylistSummary> = read(o) { page(it, ::playlistSummary) }

    fun search(o: JSONObject): SearchResults = read(o) {
        SearchResults(
            query = it.getString("query"),
            top = if (it.isNull("top")) null else topResult(it.getJSONObject("top")),
            tracks = it.getJSONArray("tracks").objects(::track),
            artists = it.getJSONArray("artists").objects(::artistSummary),
            albums = it.getJSONArray("albums").objects(::albumSummary),
            playlists = it.getJSONArray("playlists").objects(::playlistSummary),
            tracksTotal = if (it.isNull("tracksTotal")) null else it.getInt("tracksTotal"),
        )
    }

    fun artist(o: JSONObject): ArtistPage = read(o) {
        ArtistPage(
            uri = it.getString("uri"),
            name = it.getString("name"),
            imageUrl = it.stringOrNull("imageUrl"),
            contextUri = it.getString("contextUri"),
            tracksContextUri = it.getString("tracksContextUri"),
            tracks = it.getJSONArray("tracks").objects(::track),
            albums = it.getJSONArray("albums").objects(::albumSummary),
        )
    }

    fun playerState(o: JSONObject): PlayerState = read(o) {
        PlayerState(
            trackUri = it.stringOrNull("trackUri"),
            shuffle = it.getBoolean("shuffle"),
            repeat = Repeat.of(it.getString("repeat")),
            context = if (it.isNull("context")) null else it.getJSONObject("context").let { c ->
                PlayingContext(c.getString("uri"), c.getString("kind"), c.stringOrNull("name"))
            },
            next = it.getJSONArray("next").strings(),
            trackTitle = it.stringOrNull("trackTitle"),
        )
    }

    fun tracksInfo(o: JSONObject): List<TrackInfo> = read(o) {
        it.getJSONArray("tracks").objects { t ->
            TrackInfo(
                uri = t.getString("uri"),
                title = t.getString("title"),
                artists = t.getJSONArray("artists").objects(::namedUri),
                album = namedUri(t.getJSONObject("album")),
                imageUrl = t.stringOrNull("imageUrl"),
                durationMs = t.getLong("durationMs"),
            )
        }
    }

    fun saved(o: JSONObject): Boolean = read(o) { it.getBoolean("liked") }

    fun editablePage(o: JSONObject): Page<EditableEntry> = read(o) {
        page(it) { e ->
            val folder = e.getString("kind") == "folder"
            EditableEntry(
                uri = e.getString("uri"),
                name = e.getString("name"),
                imageUrl = if (folder) null else e.stringOrNull("imageUrl"),
                folder = folder,
                holds = if (folder) null else e.getBoolean("holds"),
            )
        }
    }

    fun canEdit(o: JSONObject): Boolean = read(o) { it.getBoolean("canEdit") }

    fun suggestions(o: JSONObject): List<TrackItem> = read(o) { it.getJSONArray("tracks").objects(::track) }

    fun canvas(o: JSONObject): String? = read(o) { it.stringOrNull("videoUrl") }

    /** A song's lyrics, or null when it has none. */
    fun lyrics(o: JSONObject): LyricsText? = read(o) {
        val synced = it.getBoolean("synced")
        val lines = it.getJSONArray("lines").objects { l ->
            LyricLine(if (l.isNull("ms")) null else l.getLong("ms"), l.getString("text"))
        }
        require(!synced || lines.all { l -> l.startMs != null }) { "timed lyrics with a line without a time" }
        if (lines.isEmpty()) null else LyricsText(synced, lines)
    }

    private fun namedUri(n: JSONObject) = NamedUri(n.getString("uri"), n.getString("name"))

    private fun topResult(t: JSONObject): TopResult {
        val item = t.getJSONObject("item")
        return when (val kind = t.getString("kind")) {
            "track" -> TopResult.Song(track(item))
            "artist" -> TopResult.Artist(artistSummary(item))
            "album" -> TopResult.Album(albumSummary(item))
            "playlist" -> TopResult.Playlist(playlistSummary(item))
            else -> throw IllegalArgumentException("unknown top result kind $kind")
        }
    }

    private fun playlistSummary(p: JSONObject) =
        PlaylistSummary(p.getString("uri"), p.getString("name"), p.getString("owner"), p.stringOrNull("imageUrl"))

    private fun artistSummary(a: JSONObject) = ArtistSummary(a.getString("uri"), a.getString("name"), a.stringOrNull("imageUrl"))

    private fun albumSummary(a: JSONObject) = AlbumSummary(
        uri = a.getString("uri"),
        name = a.getString("name"),
        artists = a.getJSONArray("artists").strings(),
        year = if (a.isNull("year")) null else a.getInt("year"),
        imageUrl = a.stringOrNull("imageUrl"),
    )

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

    private fun <T> JSONArray.objects(item: (JSONObject) -> T): List<T> = List(length()) { item(getJSONObject(it)) }

    private fun <T> read(o: JSONObject, parse: (JSONObject) -> T): T {
        try {
            require(o.getInt("v") == VERSION) { "unsupported answer version ${o.opt("v")}" }
            return parse(o)
        } catch (e: JSONException) {
            throw IllegalArgumentException("unexpected answer: ${e.message}", e)
        }
    }
}
