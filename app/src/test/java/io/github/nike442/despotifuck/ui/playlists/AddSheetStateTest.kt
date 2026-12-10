package io.github.nike442.despotifuck.ui.playlists

import io.github.nike442.despotifuck.spotify.CallResult
import io.github.nike442.despotifuck.spotify.EditablePlaylist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AddSheetStateTest {
    private val song = SongRef("spotify:track:t1", "Song", "Artist", null)
    private val gym = EditablePlaylist("spotify:playlist:gym", "Gym", null, holds = true)
    private val chill = EditablePlaylist("spotify:playlist:chill", "Chill", null, holds = false)
    private val sheet = AddSheetState(song).loaded(listOf(gym, chill), recent = emptyList())

    private fun holds(s: AddSheetState) = s.rows!!.associate { it.name to it.holds }

    @Test
    fun loading_showsNoTicks() {
        val loading = AddSheetState(song)
        assertNull(loading.rows)
        assertEquals(loading to null, loading.tap(gym.uri))
    }

    @Test
    fun tap_flipsAtOnceAndMarksBusy() {
        val (s, edit) = sheet.tap(chill.uri)
        assertEquals(mapOf("Gym" to true, "Chill" to true), holds(s))
        assertEquals(setOf(chill.uri), s.busy)
        assertEquals(PlaylistEdit.InPlaylist(chill.uri, song.uri, add = true), edit)
        assertEquals(PlaylistEdit.InPlaylist(gym.uri, song.uri, add = false), sheet.tap(gym.uri).second)
    }

    @Test
    fun tap_actsOnTheSongItOpenedFor() {
        // the sheet keeps the song it opened for, whatever plays now
        assertEquals("spotify:track:t1", sheet.tap(gym.uri).second!!.song)
    }

    @Test
    fun tap_whileBusy_isIgnored() {
        val (busy, _) = sheet.tap(chill.uri)
        assertEquals(busy to null, busy.tap(chill.uri))
        assertEquals(sheet to null, sheet.tap("spotify:playlist:unknown"))
    }

    @Test
    fun done_ok_clearsBusy() {
        val (busy, edit) = sheet.tap(chill.uri)
        val (s, again) = busy.done(edit!!, CallResult.Ok(Unit))
        assertEquals(emptySet<String>(), s.busy)
        assertEquals(true, holds(s)["Chill"])
        assertEquals(false, again)
        assertNull(s.message)
    }

    @Test
    fun done_refused_rollsBackAndSaysSo() {
        val (busy, edit) = sheet.tap(chill.uri)
        val (s, again) = busy.done(edit!!, CallResult.Failed("api-error"))
        assertEquals(false, holds(s)["Chill"])
        assertEquals(emptySet<String>(), s.busy)
        assertEquals("Couldn't add to Chill", s.message)
        assertEquals(false, again)
        val (busy2, edit2) = sheet.tap(gym.uri)
        assertEquals("Couldn't remove from Gym", busy2.done(edit2!!, CallResult.Failed("http-500")).first.message)
    }

    @Test
    fun done_timeout_asksAgain() {
        val (busy, edit) = sheet.tap(chill.uri)
        val (s, again) = busy.done(edit!!, CallResult.Failed("timeout"))
        assertEquals(true, again)
        assertEquals(emptySet<String>(), s.busy)
    }

    @Test
    fun loaded_whileBusy_keepsTheShownTick() {
        val (busy, _) = sheet.tap(chill.uri) // shown ticked, still being sent
        val s = busy.loaded(listOf(gym, chill), recent = emptyList()) // Spotify's answer from before the change
        assertEquals(true, holds(s)["Chill"])
        assertEquals(true, holds(s)["Gym"])
    }

    @Test
    fun loaded_ordersRecentFirst() {
        val s = AddSheetState(song).loaded(listOf(gym, chill), recent = listOf(chill.uri))
        assertEquals(listOf("Chill", "Gym"), s.rows!!.map { it.name })
    }

    @Test
    fun loadFailed_keepsTheError() {
        assertEquals("http-500", AddSheetState(song).loadFailed("http-500").error)
        assertNull(AddSheetState(song).loadFailed("http-500").loaded(listOf(gym), emptyList()).error)
    }

    @Test
    fun undone_flipsTheTickBack() {
        val (busy, edit) = sheet.tap(chill.uri)
        val added = busy.done(edit!!, CallResult.Ok(Unit)).first
        assertEquals(false, holds(added.undone(edit))["Chill"])
        assertEquals(true, holds(sheet.undone(PlaylistEdit.RemoveRow(chill.uri, song.uri, null)))["Chill"])
        assertEquals(false, holds(sheet.undone(PlaylistEdit.AddAt(gym.uri, song.uri, null)))["Gym"])
    }

    @Test
    fun undone_otherSong_changesNothing() {
        assertEquals(sheet, sheet.undone(PlaylistEdit.InPlaylist(gym.uri, "spotify:track:other", add = true)))
        assertEquals(sheet, sheet.undone(PlaylistEdit.Liked(song.uri, liked = true)))
    }

    @Test
    fun messageShown_clearsIt() {
        val (busy, edit) = sheet.tap(chill.uri)
        assertNull(busy.done(edit!!, CallResult.Failed("api-error")).first.messageShown().message)
    }

    // ---- review fix: an answer that comes after the sheet closed still says when it didn't work ----

    @Test
    fun afterClose_saysWhatFailed() {
        val add = PlaylistEdit.InPlaylist(chill.uri, song.uri, add = true)
        val remove = PlaylistEdit.InPlaylist(gym.uri, song.uri, add = false)
        assertNull(AddSheetState.afterClose(add, CallResult.Ok(Unit), "Chill"))
        assertEquals("Couldn't add to Chill", AddSheetState.afterClose(add, CallResult.Failed("http-503"), "Chill"))
        assertEquals("Couldn't remove from Gym", AddSheetState.afterClose(remove, CallResult.Failed("api-error"), "Gym"))
        assertEquals(
            "Spotify didn't confirm the change to Chill. Check the playlist.",
            AddSheetState.afterClose(add, CallResult.Failed("timeout"), "Chill"),
        )
    }
}
