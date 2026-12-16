package io.github.nike442.despotifuck.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nike442.despotifuck.spotify.AlbumSummary
import io.github.nike442.despotifuck.spotify.ArtistSummary
import io.github.nike442.despotifuck.spotify.CallResult
import io.github.nike442.despotifuck.spotify.PlaylistSummary
import io.github.nike442.despotifuck.spotify.SearchResults
import io.github.nike442.despotifuck.spotify.SpotifyLibrary
import io.github.nike442.despotifuck.spotify.TopResult
import io.github.nike442.despotifuck.spotify.TrackItem
import io.github.nike442.despotifuck.ui.playlists.ListKind
import io.github.nike442.despotifuck.ui.playlists.MenuItem
import io.github.nike442.despotifuck.ui.playlists.SongActions
import io.github.nike442.despotifuck.ui.playlists.SongMenuSheet
import io.github.nike442.despotifuck.ui.playlists.menuItems
import io.github.nike442.despotifuck.ui.playlists.ref
import io.github.nike442.despotifuck.ui.theme.DsfColors
import io.github.nike442.despotifuck.ui.theme.LocalBottomInset
import io.github.nike442.despotifuck.ui.theme.DsfShapes
import io.github.nike442.despotifuck.ui.theme.DsfText
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch

/** Waits this long after the last keystroke before searching. */
private const val TYPING_PAUSE_MS = 300L

/**
 * Search: a box at the top, then the top result, songs, artists, albums and playlists. [state] and [listState] live
 * in the shell, so Back from an artist, album or playlist shows the same words, results and scroll position.
 * [onState] changes the newest state (a search answer may land just after a key press).
 */
@Composable
fun SearchScreen(
    state: SearchState,
    onState: ((SearchState) -> SearchState) -> Unit,
    library: SpotifyLibrary,
    listState: LazyListState,
    onOpenArtist: (ArtistSummary) -> Unit,
    onOpenAlbum: (AlbumSummary) -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    songs: SongActions,
    onSeeAllSongs: (String) -> Unit,
) {
    var attempt by remember { mutableIntStateOf(0) }
    val query = state.query
    val scope = rememberCoroutineScope()
    val messages = LocalMessages.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current

    LaunchedEffect(query, attempt) {
        if (query == null || state.results?.query == query) return@LaunchedEffect // nothing typed, or already here
        delay(TYPING_PAUSE_MS)
        if (searchOnce(query, { q -> retryWhileStarting { library.search(q) } }, onState)) listState.scrollToItem(0)
    }

    // the keyboard steps aside when the results are dragged (not when new results jump back to the top)
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.filterIsInstance<DragInteraction.Start>().collect {
            keyboard?.hide()
            focus.clearFocus()
        }
    }

    var menuFor by remember { mutableStateOf<TrackItem?>(null) }
    menuFor?.let { t ->
        SongMenuSheet(
            track = t,
            items = menuItems(ListKind.Search, editable = false),
            library = library,
            onPick = { if (it == MenuItem.AddToPlaylist) songs.onAddToPlaylist(t.ref()) },
            onOpen = songs.onOpen,
            onDismiss = { menuFor = null },
        )
    }

    fun playSong(uri: String) {
        scope.launch {
            val r = library.playSong(uri)
            if (r is CallResult.Failed) messages.show(ErrorText.ofPlay(r.error))
        }
    }

    Column(Modifier.fillMaxSize()) {
        SearchBox(
            text = state.text,
            onText = { t -> onState { it.typed(t) } },
            onSearchKey = {
                keyboard?.hide()
                focus.clearFocus()
            },
        )
        val results = state.results
        val error = state.error
        when {
            query == null -> Text(
                "Find songs, artists, albums and playlists.",
                style = DsfText.RowSubtitle,
                modifier = Modifier.padding(16.dp),
            )
            error != null -> ErrorBox(error, onRetry = {
                onState { it.copy(error = null) }
                attempt++
            })
            results == null -> Spinner()
            results.isEmpty() -> Text("No results for “$query”", style = DsfText.RowSubtitle, modifier = Modifier.padding(16.dp))
            else -> LazyColumn(
                Modifier.fillMaxSize().imePadding(),
                state = listState,
                contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current),
            ) {
                results.top?.let { top ->
                    item { SectionTitle("Top result") }
                    item {
                        TopCard(top) {
                            when (top) {
                                is TopResult.Song -> if (top.track.playable) playSong(top.track.uri)
                                is TopResult.Artist -> onOpenArtist(top.artist)
                                is TopResult.Album -> onOpenAlbum(top.album)
                                is TopResult.Playlist -> onOpenPlaylist(top.playlist)
                            }
                        }
                    }
                }
                if (results.tracks.isNotEmpty()) {
                    item { SectionTitle("Songs") }
                    items(results.tracks) { t -> TrackRow(t, onLongClick = { menuFor = t }) { playSong(t.uri) } }
                    if (results.hasMoreSongs) item {
                        // the words these results are for (the field may already hold newer ones)
                        Text(
                            "See all songs",
                            style = DsfText.RowTitle,
                            color = DsfColors.Accent,
                            modifier = Modifier.fillMaxWidth().clickable { onSeeAllSongs(results.query) }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        )
                    }
                }
                if (results.artists.isNotEmpty()) item { ArtistShelf("Artists", results.artists, onOpenArtist) }
                if (results.albums.isNotEmpty()) item { AlbumShelf("Albums", results.albums, onOpenAlbum) }
                if (results.playlists.isNotEmpty()) item { PlaylistShelf("Playlists", results.playlists, onOpenPlaylist) }
            }
        }
    }
}

private fun SearchResults.isEmpty() =
    top == null && tracks.isEmpty() && artists.isEmpty() && albums.isEmpty() && playlists.isEmpty()

@Composable
private fun SearchBox(text: String, onText: (String) -> Unit, onSearchKey: () -> Unit) {
    TextField(
        value = text,
        onValueChange = onText,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        placeholder = { Text("Songs, artists, albums, playlists", maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = if (text.isEmpty()) null else {
            { IconButton(onClick = { onText("") }) { Icon(Icons.Filled.Close, contentDescription = "Clear") } }
        },
        singleLine = true,
        shape = DsfShapes.Pill,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearchKey() }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = DsfColors.Card,
            unfocusedContainerColor = DsfColors.Card,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedTextColor = DsfColors.Text,
            unfocusedTextColor = DsfColors.Text,
            cursorColor = DsfColors.Accent,
            focusedPlaceholderColor = DsfColors.TextSecondary,
            unfocusedPlaceholderColor = DsfColors.TextSecondary,
            focusedLeadingIconColor = DsfColors.TextSecondary,
            unfocusedLeadingIconColor = DsfColors.TextSecondary,
            focusedTrailingIconColor = DsfColors.TextSecondary,
            unfocusedTrailingIconColor = DsfColors.TextSecondary,
        ),
    )
}

/** The top result: picture (round for an artist), name and what it is. */
@Composable
private fun TopCard(top: TopResult, onClick: () -> Unit) {
    val (title, kind, imageUrl) = when (top) {
        is TopResult.Song -> Triple(top.track.title, "Song", top.track.imageUrl)
        is TopResult.Artist -> Triple(top.artist.name, "Artist", top.artist.imageUrl)
        is TopResult.Album -> Triple(top.album.name, "Album", top.album.imageUrl)
        is TopResult.Playlist -> Triple(top.playlist.name, "Playlist", top.playlist.imageUrl)
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(imageUrl, Modifier.size(88.dp), if (top is TopResult.Artist) CircleShape else DsfShapes.Card)
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(title, style = DsfText.SectionHeading, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(kind, style = DsfText.RowSubtitle)
        }
    }
}
