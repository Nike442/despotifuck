package io.github.nike442.despotifuck.ui.playlists

import io.github.nike442.despotifuck.spotify.CallResult
import io.github.nike442.despotifuck.spotify.EditablePlaylist

/** The song a sheet or menu acts on, fixed when it opens (the playing song may change meanwhile). */
data class SongRef(val uri: String, val title: String, val artist: String, val imageUrl: String?)

/**
 * The Add to playlist sheet: Niko's playlists with a tick on those holding [song]. Ticks come only from Spotify
 * ([rows] is null until it answers); a tap flips the tick at once and the row stays busy until Spotify answers.
 */
data class AddSheetState(
    val song: SongRef,
    val rows: List<EditablePlaylist>? = null,
    val busy: Set<String> = emptySet(),
    val error: String? = null,
    val message: String? = null,
) {
    /** Spotify's list arrived: ordered recent-first; a row still being changed keeps the tick it shows. */
    fun loaded(list: List<EditablePlaylist>, recent: List<String>): AddSheetState {
        val shown = rows.orEmpty().associate { it.uri to it.holds }
        val ordered = RecentPlaylists.order(list, recent).map {
            if (it.uri in busy && it.uri in shown) it.copy(holds = shown[it.uri]) else it
        }
        return copy(rows = ordered, error = null)
    }

    fun loadFailed(error: String): AddSheetState = copy(error = error)

    /** A tap on a row: the change to send (for the sheet's own song), or null while loading, busy or unknown. */
    fun tap(playlist: String): Pair<AddSheetState, PlaylistEdit.InPlaylist?> {
        val list = rows ?: return this to null
        if (playlist in busy) return this to null
        val row = list.firstOrNull { it.uri == playlist } ?: return this to null
        val add = row.holds != true
        val next = copy(rows = list.map { if (it.uri == playlist) it.copy(holds = add) else it }, busy = busy + playlist)
        return next to PlaylistEdit.InPlaylist(playlist, song.uri, add)
    }

    /**
     * Spotify answered [edit]. Refused: the tick goes back and a message says so. No answer in time: the second
     * value is true, and the sheet asks Spotify for the list again instead of guessing.
     */
    fun done(edit: PlaylistEdit.InPlaylist, result: CallResult<Unit>): Pair<AddSheetState, Boolean> {
        val cleared = copy(busy = busy - edit.playlist)
        return when {
            result is CallResult.Ok -> cleared to false
            result is CallResult.Failed && result.error == TIMEOUT -> cleared to true
            else -> {
                val name = rows?.firstOrNull { it.uri == edit.playlist }?.name ?: "playlist"
                cleared.copy(
                    rows = rows?.map { if (it.uri == edit.playlist) it.copy(holds = !edit.add) else it },
                    message = if (edit.add) "Couldn't add to $name" else "Couldn't remove from $name",
                ) to false
            }
        }
    }

    /** An Undo made while the sheet is open: that playlist's tick goes back to what it was before [edit]. */
    fun undone(edit: PlaylistEdit): AddSheetState {
        if (edit.song != song.uri) return this
        val playlist = edit.playlist ?: return this
        val before = when (edit) {
            is PlaylistEdit.InPlaylist -> !edit.add
            is PlaylistEdit.AddAt -> false
            is PlaylistEdit.RemoveRow -> true
            is PlaylistEdit.Liked -> return this
        }
        return copy(rows = rows?.map { if (it.uri == playlist) it.copy(holds = before) else it })
    }

    fun messageShown(): AddSheetState = copy(message = null)

    companion object {
        private const val TIMEOUT = "timeout"

        /** What to say when Spotify answers [edit] after the sheet closed (null: it went through). */
        fun afterClose(edit: PlaylistEdit.InPlaylist, result: CallResult<Unit>, name: String): String? = when {
            result is CallResult.Ok -> null
            result is CallResult.Failed && result.error == TIMEOUT -> "Spotify didn't confirm the change to $name. Check the playlist."
            edit.add -> "Couldn't add to $name"
            else -> "Couldn't remove from $name"
        }
    }
}
