package io.github.nike442.despotifuck.ui.playlists

import io.github.nike442.despotifuck.spotify.CallResult
import io.github.nike442.despotifuck.spotify.Caller
import io.github.nike442.despotifuck.spotify.SpotifyLibrary
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistEditTest {
    private val p = "spotify:playlist:e1"
    private val s = "spotify:track:t1"

    @Test
    fun undo_ofEachKind() {
        assertEquals(PlaylistEdit.InPlaylist(p, s, add = false), PlaylistEdit.InPlaylist(p, s, add = true).undo())
        assertEquals(PlaylistEdit.InPlaylist(p, s, add = true), PlaylistEdit.InPlaylist(p, s, add = false).undo())
        assertEquals(PlaylistEdit.AddAt(p, s, beforeUid = "u2"), PlaylistEdit.RemoveRow(p, s, beforeUid = "u2").undo())
        assertEquals(PlaylistEdit.AddAt(p, s, beforeUid = null), PlaylistEdit.RemoveRow(p, s, beforeUid = null).undo())
        assertEquals(PlaylistEdit.InPlaylist(p, s, add = false), PlaylistEdit.AddAt(p, s, beforeUid = null).undo())
        assertEquals(PlaylistEdit.Liked(s, liked = true), PlaylistEdit.Liked(s, liked = false).undo())
    }

    @Test
    fun message_namesThePlaylist() {
        assertEquals("Added to Gym", PlaylistEdit.InPlaylist(p, s, add = true).message("Gym"))
        assertEquals("Removed from Gym", PlaylistEdit.InPlaylist(p, s, add = false).message("Gym"))
        assertEquals("Removed from Gym", PlaylistEdit.RemoveRow(p, s, null).message("Gym"))
        assertEquals("Added to Gym", PlaylistEdit.AddAt(p, s, null).message("Gym"))
        assertEquals("Removed from Liked Songs", PlaylistEdit.Liked(s, liked = false).message(null))
        assertEquals("Added to Liked Songs", PlaylistEdit.Liked(s, liked = true).message("ignored"))
    }

    @Test
    fun message_withoutName() {
        assertEquals("Added to playlist", PlaylistEdit.InPlaylist(p, s, add = true).message(null))
        assertEquals("Removed from playlist", PlaylistEdit.RemoveRow(p, s, null).message(null))
    }

    @Test
    fun playlist_isNullOnlyForLikedSongs() {
        assertEquals(p, PlaylistEdit.AddAt(p, s, null).playlist)
        assertEquals(null, PlaylistEdit.Liked(s, true).playlist)
    }

    @Test
    fun apply_callsTheRightFunction() = runTest {
        val seen = mutableListOf<Pair<String, JSONObject>>()
        val lib = SpotifyLibrary(object : Caller {
            override suspend fun call(fn: String, args: JSONObject): CallResult<JSONObject> {
                seen += fn to args
                return CallResult.Ok(JSONObject("""{"v":1}"""))
            }
        }, delayMs = {})

        lib.applyEdit(PlaylistEdit.InPlaylist(p, s, add = true))
        lib.applyEdit(PlaylistEdit.RemoveRow(p, s, beforeUid = "u2"))
        lib.applyEdit(PlaylistEdit.AddAt(p, s, beforeUid = "u2"))
        lib.applyEdit(PlaylistEdit.Liked(s, liked = false))

        assertEquals(listOf("playlist.curate", "playlist.curate", "playlist.add", "track.like"), seen.map { it.first })
        assertEquals(true, seen[0].second.getBoolean("add"))
        assertEquals(false, seen[1].second.getBoolean("add")) // a removal is by song, as Spotify's page does
        assertEquals("u2", seen[2].second.getString("beforeUid"))
        assertEquals(false, seen[3].second.getBoolean("liked"))
    }

    // ---- review fix: Undo of a removal never loses the song ----

    private fun libraryAnswering(seen: MutableList<JSONObject>, answer: (JSONObject) -> CallResult<JSONObject>) =
        SpotifyLibrary(object : Caller {
            override suspend fun call(fn: String, args: JSONObject): CallResult<JSONObject> {
                seen += args
                return answer(args)
            }
        }, delayMs = {})

    @Test
    fun apply_putBackRefused_addsAtTheEnd() = runTest {
        val seen = mutableListOf<JSONObject>()
        val lib = libraryAnswering(seen) { if (it.has("beforeUid")) CallResult.Failed("api-error") else CallResult.Ok(JSONObject("""{"v":1}""")) }

        assertEquals(CallResult.Ok(Unit), lib.applyEdit(PlaylistEdit.AddAt(p, s, beforeUid = "u2")))
        assertEquals(listOf(true, false), seen.map { it.has("beforeUid") })
    }

    @Test
    fun apply_putBackWithoutAnswer_isNotSentTwice() = runTest {
        val seen = mutableListOf<JSONObject>()
        val lib = libraryAnswering(seen) { CallResult.Failed("timeout") } // it may have gone through: don't add it twice

        assertEquals(CallResult.Failed("timeout"), lib.applyEdit(PlaylistEdit.AddAt(p, s, beforeUid = "u2")))
        assertEquals(1, seen.size)
    }
}
