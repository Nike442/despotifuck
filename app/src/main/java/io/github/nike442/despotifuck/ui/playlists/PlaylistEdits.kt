package io.github.nike442.despotifuck.ui.playlists

import android.content.SharedPreferences
import io.github.nike442.despotifuck.ui.theme.frosted
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.nike442.despotifuck.spotify.CallResult
import io.github.nike442.despotifuck.spotify.SpotifyLibrary
import io.github.nike442.despotifuck.ui.ErrorText
import io.github.nike442.despotifuck.ui.theme.DsfColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Sends Niko's playlist changes (one at a time per song and playlist, in order), shows each one's message with Undo
 * at the bottom, and remembers the playlists he used last. [scope] outlives the screens, so a change finishes even
 * if the screen that made it closes. Everything runs on the main thread.
 */
class PlaylistEdits(
    private val library: SpotifyLibrary,
    private val scope: CoroutineScope,
    val snackbar: SnackbarHostState,
    private val prefs: SharedPreferences,
) {
    private val recentFlow = MutableStateFlow(readRecent())

    /** The playlists Niko changed last, newest first (uris only, kept on the phone). */
    val recent: StateFlow<List<String>> = recentFlow.asStateFlow()

    private val changedFlow = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** A revision per playlist uri: it goes up when the playlist was changed from elsewhere, so an open list reloads. */
    val changed: StateFlow<Map<String, Int>> = changedFlow.asStateFlow()

    private val undoneFlow = MutableSharedFlow<PlaylistEdit>(extraBufferCapacity = 16)

    /** A change that Undo took back (the change itself, not its opposite). */
    val undone: SharedFlow<PlaylistEdit> = undoneFlow.asSharedFlow()

    private val appliedFlow = MutableSharedFlow<PlaylistEdit>(extraBufferCapacity = 16)

    /** Every change Spotify took, Undo's opposite changes included (Now Playing's ♡ follows Liked Songs from it). */
    val applied: SharedFlow<PlaylistEdit> = appliedFlow.asSharedFlow()

    private val locks = HashMap<String, Mutex>()
    private var offer: Job? = null

    /**
     * Sends [e]. Done: the playlist goes first in [recent], lists other than [fromList] showing it reload, and the
     * message "Added to Gym" · Undo replaces any earlier one. [onDone] always gets the answer, so the caller can put
     * back what it showed.
     */
    fun run(e: PlaylistEdit, playlistName: String?, fromList: String?, onDone: (CallResult<Unit>) -> Unit = {}) {
        scope.launch {
            val result = send(e)
            if (result is CallResult.Ok) {
                appliedFlow.emit(e)
                e.playlist?.let { p ->
                    used(p)
                    if (p != fromList) bump(p)
                }
                offerUndo(e, playlistName, fromList)
            }
            onDone(result)
        }
    }

    private fun offerUndo(e: PlaylistEdit, name: String?, fromList: String?) {
        offer?.cancel() // a second change replaces the message; the first change stays done
        offer = scope.launch {
            snackbar.makeRoomForUndo()
            val r = snackbar.showSnackbar(e.message(name), actionLabel = UNDO, duration = SnackbarDuration.Short)
            if (r == SnackbarResult.ActionPerformed) scope.launch { undo(e, fromList) }
        }
    }

    private suspend fun undo(e: PlaylistEdit, fromList: String?) {
        val back = e.undo()
        val result = send(back)
        if (result is CallResult.Ok) appliedFlow.emit(back)
        e.playlist?.let { if (it != fromList) bump(it) }
        when (result) {
            is CallResult.Ok -> undoneFlow.emit(e)
            is CallResult.Failed -> snackbar.showSnackbar("Couldn't undo. " + ErrorText.of(result.error))
        }
    }

    private suspend fun send(e: PlaylistEdit): CallResult<Unit> {
        val lock = locks.getOrPut((e.playlist ?: LIKED) + " " + e.song) { Mutex() }
        return lock.withLock { library.applyEdit(e) }
    }

    private fun used(playlist: String) {
        val r = RecentPlaylists.used(recentFlow.value, playlist)
        recentFlow.value = r
        prefs.edit().putString(KEY, r.joinToString("\n")).apply()
    }

    private fun bump(playlist: String) {
        val now = changedFlow.value
        changedFlow.value = now + (playlist to (now[playlist] ?: 0) + 1)
    }

    private fun readRecent(): List<String> = prefs.getString(KEY, null).orEmpty().split('\n').filter { it.isNotBlank() }

    companion object {
        /** The prefs key of the "recently used" playlist order (Log out forgets it). */
        const val KEY = "recent"
        private const val UNDO = "Undo"
        private const val LIKED = "liked"
    }
}

/**
 * An Undo shows at once: a plain message on screen gives way (before 2026-12-13 a 4 s message held it back). An earlier
 * Undo is replaced by its own code ([PlaylistEdits] cancels it).
 */
fun SnackbarHostState.makeRoomForUndo() {
    currentSnackbarData?.takeIf { it.visuals.actionLabel == null }?.dismiss()
}

/** Where the Undo messages show; frosted whatever the Look setting (it is for the tab bar and the mini-player). */
@Composable
fun UndoSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier.padding(horizontal = 8.dp)) { data ->
        Snackbar(
            data,
            modifier = Modifier.frosted(RoundedCornerShape(12.dp), followsLook = false),
            shape = RoundedCornerShape(12.dp),
            containerColor = Color.Transparent,
            contentColor = Color.White,
            actionColor = DsfColors.Accent,
        )
    }
}
