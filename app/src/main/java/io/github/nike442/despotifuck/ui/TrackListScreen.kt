package io.github.nike442.despotifuck.ui

import io.github.nike442.despotifuck.ui.playlists.isLocalSong
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nike442.despotifuck.spotify.CallResult
import io.github.nike442.despotifuck.spotify.SpotifyLibrary
import io.github.nike442.despotifuck.spotify.TrackItem
import io.github.nike442.despotifuck.spotify.TrackPage
import io.github.nike442.despotifuck.ui.playlists.ListKind
import io.github.nike442.despotifuck.ui.playlists.MenuItem
import io.github.nike442.despotifuck.ui.playlists.PlaylistEdit
import io.github.nike442.despotifuck.ui.playlists.SongActions
import io.github.nike442.despotifuck.ui.playlists.SongMenuSheet
import io.github.nike442.despotifuck.ui.playlists.Suggestions
import io.github.nike442.despotifuck.ui.playlists.SuggestionsSection
import io.github.nike442.despotifuck.ui.playlists.menuItems
import io.github.nike442.despotifuck.ui.playlists.ref
import io.github.nike442.despotifuck.ui.playlists.removalFor
import io.github.nike442.despotifuck.ui.theme.DsfColors
import io.github.nike442.despotifuck.ui.theme.LocalBottomInset
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Rows left below the last visible one when the next page starts loading. */
private const val PREFETCH_ROWS = 20

/** A row this list took out (or a suggestion it added), kept so Undo can put it back where it was. */
private data class Taken(val track: TrackItem, val index: Int, val next: TrackItem?)

/** The long-press menu's song; [index] is -1 for a suggestion. */
private data class MenuFor(val index: Int, val track: TrackItem)

/**
 * A playlist, an album or Liked Songs: header, Play / Shuffle, and the songs, loaded page by page while scrolling.
 * [key] identifies the list (its route); [loadPage] fetches one page. [playlistUri]: the playlist shown (null for
 * albums and Liked Songs); when Niko can change it, its rows can be removed and Spotify's suggestions follow the
 * last song.
 */
@Composable
fun TrackListScreen(
    key: Any,
    title: String,
    library: SpotifyLibrary,
    kind: ListKind,
    playlistUri: String?,
    songs: SongActions,
    loadPage: suspend (offset: Int, limit: Int) -> CallResult<TrackPage>,
) {
    var pager by remember(key) { mutableStateOf(TrackPager()) }
    var error by remember(key) { mutableStateOf<String?>(null) }
    var attempt by remember(key) { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val edits = songs.edits

    // M3b: whether Niko can change this playlist, the menu, the suggestions, and this list's own changes
    var editable by remember(key) { mutableStateOf(false) }
    var menuFor by remember(key) { mutableStateOf<MenuFor?>(null) }
    var suggestions by remember(key) { mutableStateOf(Suggestions()) }
    var suggestAttempt by remember(key) { mutableIntStateOf(0) }
    var suggestLoading by remember(key) { mutableStateOf(false) }
    val taken = remember(key) { HashMap<PlaylistEdit, Taken>() }
    val revision = edits.changed.collectAsState().value.let { m -> playlistUri?.let { m[it] } } ?: 0
    var seenRevision by remember(key) { mutableIntStateOf(revision) }

    fun reload() {
        pager = TrackPager()
        error = null
        attempt++
    }

    LaunchedEffect(key, attempt) {
        error = null
        while (true) {
            // the next offset, once the list is empty or scrolled near its end; waits here when all is loaded
            val next = snapshotFlow {
                val info = listState.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull()?.index
                val nearEnd = pager.total == null || last == null || last >= info.totalItemsCount - PREFETCH_ROWS
                if (nearEnd) pager.nextOffset() else null
            }.filterNotNull().first()
            when (val r = retryWhileStarting { loadPage(next, pager.limit) }) {
                is CallResult.Ok -> {
                    val (after, fit) = pager.take(r.value, askedAt = next)
                    pager = after
                    if (fit == PageFit.WRONG) {
                        error = "bad-response" // Spotify answered with another page than asked: stop, don't loop
                        break
                    } // STALE: a row was removed or put back meanwhile; the loop asks again at the new offset
                }
                is CallResult.Failed -> {
                    error = r.error
                    break
                }
            }
        }
    }

    // the playlist was changed from elsewhere (the "+" sheet): load it again
    LaunchedEffect(revision) {
        if (revision != seenRevision) {
            seenRevision = revision
            reload()
        }
    }

    LaunchedEffect(key) {
        if (kind == ListKind.Playlist && playlistUri != null) {
            editable = (retryWhileStarting { library.canEdit(playlistUri) } as? CallResult.Ok)?.value == true
        }
    }

    LaunchedEffect(key, editable, suggestAttempt) {
        if (!editable || playlistUri == null) return@LaunchedEffect
        suggestLoading = true
        suggestions = when (val r = library.suggestions(playlistUri, suggestions.skipIds)) {
            is CallResult.Ok -> suggestions.loaded(r.value)
            is CallResult.Failed -> suggestions.loadFailed()
        }
        suggestLoading = false
    }

    // Undo of this list's own changes: the row comes back (or, for ⊕, goes)
    LaunchedEffect(key) {
        edits.undone.collect { e ->
            val t = taken.remove(e) ?: return@collect
            pager = when (e) {
                is PlaylistEdit.RemoveRow -> {
                    val row = t.track.copy(uid = null) // its new uid is Spotify's; a tap plays it by position
                    val at = t.next?.uid?.let { u -> pager.items.indexOfFirst { it.uid == u } }?.takeIf { it >= 0 }
                    if (at != null) pager.inserted(row, at) else pager.appended(row) // Spotify put it last
                }
                is PlaylistEdit.Liked -> pager.inserted(t.track, 0) // liked again: the newest, at the top
                is PlaylistEdit.AddAt -> {
                    val at = pager.items.indexOfLast { it.uri == e.song }
                    if (at >= 0) pager.without(at) else pager.copy(total = pager.total?.minus(1))
                }
                is PlaylistEdit.InPlaylist -> pager
            }
        }
    }

    fun toast(text: String) = messages.show(text)

    /** A change made here failed: no answer, or several copies gone, means ask Spotify again; else put the row back. */
    fun failed(r: CallResult.Failed, askAgain: Boolean, what: String, putBack: () -> TrackPager) {
        if (r.error == "timeout" || askAgain) reload() else pager = putBack()
        toast(if (r.error == "timeout") ErrorText.of(r.error) else what)
    }

    val listName = pager.header?.name ?: title

    fun removeRow(t: TrackItem) {
        val uri = playlistUri ?: return
        val i = pager.items.indexOf(t).takeIf { it >= 0 } ?: return
        val copies = pager.items.count { it.uri == t.uri }
        val edit = removalFor(uri, t, next = pager.items.drop(i + 1).firstOrNull { it.uri != t.uri })
        val at = pager.items.take(i).count { it.uri != t.uri }
        taken[edit] = Taken(t, at, pager.items.drop(i + 1).firstOrNull { it.uri != t.uri })
        pager = pager.without(i)
        edits.run(edit, listName, fromList = uri) { r ->
            if (r is CallResult.Failed) {
                taken.remove(edit)
                failed(r, askAgain = copies > 1, what = "Couldn't remove from $listName") { pager.inserted(t, at) }
            }
        }
    }

    fun removeLiked(t: TrackItem) {
        val i = pager.items.indexOf(t).takeIf { it >= 0 } ?: return
        val edit = PlaylistEdit.Liked(t.uri, liked = false)
        taken[edit] = Taken(t, i, null)
        pager = pager.without(i)
        edits.run(edit, null, fromList = null) { r ->
            if (r is CallResult.Failed) {
                taken.remove(edit)
                failed(r, askAgain = false, what = "Couldn't update Liked Songs") { pager.inserted(t, i) }
            }
        }
    }

    fun addSuggestion(t: TrackItem) {
        val uri = playlistUri ?: return
        suggestions = suggestions.adding(t.uri) ?: return
        val edit = PlaylistEdit.AddAt(uri, t.uri, beforeUid = null)
        edits.run(edit, listName, fromList = uri) { r ->
            when (r) {
                is CallResult.Ok -> {
                    taken[edit] = Taken(t, -1, null)
                    suggestions = suggestions.added(t.uri)
                    if (suggestions.emptied) suggestAttempt++ // all ten added: bring new ones
                    pager = pager.appended(t.copy(uid = null))
                }
                is CallResult.Failed -> {
                    suggestions = suggestions.addFailed(t.uri)
                    if (r.error == "timeout") reload()
                    toast(if (r.error == "timeout") ErrorText.of(r.error) else "Couldn't add to $listName")
                }
            }
        }
    }

    fun play(track: TrackItem?, index: Int?, shuffle: Boolean?) {
        val contextUri = pager.contextUri ?: return
        scope.launch {
            val r = library.play(contextUri, track?.uri, track?.uid, index, shuffle)
            if (r is CallResult.Failed) toast(ErrorText.ofPlay(r.error))
        }
    }

    fun playSong(t: TrackItem) {
        scope.launch {
            val r = library.playSong(t.uri)
            if (r is CallResult.Failed) toast(ErrorText.ofPlay(r.error))
        }
    }

    menuFor?.let { m ->
        SongMenuSheet(
            track = m.track,
            items = if (m.index < 0) menuItems(ListKind.Suggestions, editable) else menuItems(kind, editable),
            library = library,
            onPick = { item ->
                when (item) {
                    MenuItem.AddToPlaylist -> songs.onAddToPlaylist(m.track.ref())
                    MenuItem.RemoveFromPlaylist -> removeRow(m.track)
                    MenuItem.RemoveFromLiked -> removeLiked(m.track)
                    MenuItem.GoToArtist, MenuItem.GoToAlbum -> {}
                }
            },
            onOpen = songs.onOpen,
            onDismiss = { menuFor = null },
        )
    }

    val failed = error
    val search = kind == ListKind.Search
    if (pager.total == null) {
        if (failed != null) ErrorBox(failed, onRetry = { attempt++ }) else Spinner()
        return
    }

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
        item {
            ListHeader(
                title = listName,
                subtitle = if (search) "Songs"
                else listOfNotNull(pager.header?.owner?.takeIf { it.isNotEmpty() }, songCount(pager.total ?: 0)).joinToString(" · "),
                imageUrl = pager.header?.imageUrl,
                showCover = !search,
                onPlay = if (search) null else ({ play(null, null, shuffle = false) }),
                onShuffle = if (search) null else ({ play(null, null, shuffle = true) }),
            )
        }
        // Liked Songs have no uid: the list position is the song's place in the list
        itemsIndexed(pager.items) { i, t ->
            // a song found by search plays on its own, as in Search
            // a local file can't be added, removed or followed to its artist: no menu
            TrackRow(t, onLongClick = if (isLocalSong(t.uri)) null else { { menuFor = MenuFor(i, t) } }) { if (search) playSong(t) else play(t, if (t.uid == null) i else null, null) }
        }
        item {
            when {
                failed != null -> ErrorBox(failed, onRetry = { attempt++ })
                pager.nextOffset() != null -> Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = DsfColors.Accent, modifier = Modifier.size(28.dp))
                }
            }
        }
        if (editable && failed == null && pager.nextOffset() == null && suggestions.visible) {
            item {
                SuggestionsSection(
                    s = suggestions,
                    loading = suggestLoading,
                    onAdd = { addSuggestion(it) },
                    onPlay = { playSong(it) },
                    onMenu = { menuFor = MenuFor(-1, it) },
                    onRefresh = { suggestAttempt++ },
                )
            }
        }
    }
}
