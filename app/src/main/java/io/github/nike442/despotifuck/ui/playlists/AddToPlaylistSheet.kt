package io.github.nike442.despotifuck.ui.playlists

import androidx.compose.foundation.clickable
import io.github.nike442.despotifuck.ui.theme.FrostBehindWindow
import io.github.nike442.despotifuck.ui.theme.LocalHaze
import androidx.compose.runtime.CompositionLocalProvider
import io.github.nike442.despotifuck.ui.theme.FrostSheetTint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.github.nike442.despotifuck.ui.LocalMessages
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nike442.despotifuck.spotify.CallResult
import io.github.nike442.despotifuck.spotify.EditablePlaylist
import io.github.nike442.despotifuck.spotify.SpotifyLibrary
import io.github.nike442.despotifuck.ui.Cover
import io.github.nike442.despotifuck.ui.ErrorBox
import io.github.nike442.despotifuck.ui.ErrorText
import io.github.nike442.despotifuck.ui.Spinner
import io.github.nike442.despotifuck.ui.nowplaying.Grey
import io.github.nike442.despotifuck.ui.theme.DsfColors
import kotlinx.coroutines.launch

/**
 * "Add to playlist" for [song]: Niko's playlists, a tick on each that holds it (from Spotify). Tap adds or removes;
 * Done, Back or a swipe down closes it. The Undo message shows inside the sheet while it is open.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(song: SongRef, library: SpotifyLibrary, edits: PlaylistEdits, onDismiss: () -> Unit) {
    var state by remember(song) { mutableStateOf(AddSheetState(song)) }
    var attempt by remember(song) { mutableIntStateOf(0) }
    val messages = LocalMessages.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // Spotify can answer after the sheet closed (Done right after a tap): then a failure is said in a message
    val open = remember { booleanArrayOf(true) }
    DisposableEffect(Unit) { onDispose { open[0] = false } }

    var asking by remember(song) { mutableStateOf(false) }
    LaunchedEffect(song, attempt) {
        asking = true
        val answer = library.editablePlaylists(song.uri)
        asking = false
        when (val r = answer) {
            is CallResult.Ok -> state = state.loaded(r.value, edits.recent.value)
            is CallResult.Failed -> {
                if (state.rows != null) messages.show(ErrorText.of(r.error))
                state = state.loadFailed(r.error)
            }
        }
    }
    LaunchedEffect(state.message) {
        val m = state.message ?: return@LaunchedEffect
        messages.show(m)
        state = state.messageShown()
    }
    LaunchedEffect(edits) { edits.undone.collect { state = state.undone(it) } }

    fun tap(playlist: EditablePlaylist) {
        val (next, edit) = state.tap(playlist.uri)
        state = next
        if (edit == null) return
        edits.run(edit, playlist.name, fromList = null) { result ->
            if (!open[0]) {
                AddSheetState.afterClose(edit, result, playlist.name)?.let { messages.show(it) }
            } else {
                val (after, askAgain) = state.done(edit, result)
                state = after
                if (askAgain) attempt++ // no answer in time: ask Spotify instead of guessing
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FrostSheetTint,
        contentColor = Color.White,
    ) {
        FrostBehindWindow()
        Box(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Add to playlist", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.weight(1f))
                    TextButton(onClick = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } }) {
                        Text("Done", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = DsfColors.Accent)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Cover(song.imageUrl, Modifier.size(56.dp), RoundedCornerShape(8.dp))
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(song.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, fontSize = 14.sp, color = Grey, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                val rows = state.rows
                val error = state.error
                when {
                    rows == null && error != null -> ErrorBox(error, onRetry = { attempt++ }, modifier = Modifier.height(220.dp), retrying = asking)
                    rows == null -> Box(Modifier.fillMaxWidth().height(220.dp)) { Spinner() }
                    rows.isEmpty() -> Text(
                        "No playlists to add to.",
                        fontSize = 15.sp,
                        color = Grey,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                    )
                    else -> LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                        items(rows, key = { it.uri }) { p -> PlaylistRow(p, busy = p.uri in state.busy) { tap(p) } }
                    }
                }
            }
            CompositionLocalProvider(LocalHaze provides null) {
                UndoSnackbarHost(edits.snackbar, Modifier.align(Alignment.TopCenter).padding(top = 50.dp))
            }
        }
    }
}

@Composable
private fun PlaylistRow(p: EditablePlaylist, busy: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !busy, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .semantics { if (p.holds == true) contentDescription = "${p.name}, added" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(p.imageUrl, Modifier.size(48.dp), RoundedCornerShape(6.dp))
        Text(
            p.name,
            fontSize = 16.sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
        )
        Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
            when {
                busy -> CircularProgressIndicator(Modifier.size(18.dp), color = DsfColors.Accent, strokeWidth = 2.dp)
                p.holds == true -> Icon(Icons.Filled.Check, null, tint = DsfColors.Accent)
            }
        }
    }
}
