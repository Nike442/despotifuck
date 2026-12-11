package io.github.nike442.despotifuck.ui

import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.nike442.despotifuck.spotify.AlbumSummary
import io.github.nike442.despotifuck.spotify.ArtistPage
import io.github.nike442.despotifuck.spotify.CallResult
import io.github.nike442.despotifuck.spotify.SpotifyLibrary
import io.github.nike442.despotifuck.spotify.TrackItem
import io.github.nike442.despotifuck.ui.nav.Route
import io.github.nike442.despotifuck.ui.playlists.ListKind
import io.github.nike442.despotifuck.ui.playlists.MenuItem
import io.github.nike442.despotifuck.ui.playlists.SongActions
import io.github.nike442.despotifuck.ui.playlists.SongMenuSheet
import io.github.nike442.despotifuck.ui.playlists.menuItems
import io.github.nike442.despotifuck.ui.playlists.ref
import kotlinx.coroutines.launch
import io.github.nike442.despotifuck.ui.theme.LocalBottomInset

/** An artist: picture, Play / Shuffle (the artist's own mix), popular songs, and their releases. */
@Composable
fun ArtistScreen(route: Route.Artist, library: SpotifyLibrary, songs: SongActions, onOpenAlbum: (AlbumSummary) -> Unit) {
    var menuFor by remember(route) { mutableStateOf<TrackItem?>(null) }
    menuFor?.let { t ->
        SongMenuSheet(
            track = t,
            items = menuItems(ListKind.Artist, editable = false),
            library = library,
            onPick = { if (it == MenuItem.AddToPlaylist) songs.onAddToPlaylist(t.ref()) },
            onOpen = songs.onOpen,
            onDismiss = { menuFor = null },
        )
    }
    var state by remember(route) { mutableStateOf<LoadState<ArtistPage>>(LoadState.Loading) }
    var attempt by remember(route) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(route, attempt) {
        state = LoadState.Loading
        state = retryWhileStarting { library.artist(route.uri) }.toLoadState()
    }

    fun play(send: suspend () -> CallResult<Unit>) {
        scope.launch {
            val r = send()
            if (r is CallResult.Failed) Toast.makeText(context, ErrorText.of(r.error), Toast.LENGTH_SHORT).show()
        }
    }

    when (val s = state) {
        LoadState.Loading -> Spinner()
        is LoadState.Failed -> ErrorBox(s.error, onRetry = { attempt++ })
        is LoadState.Loaded -> {
            val a = s.value
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
                item {
                    ListHeader(
                        title = a.name.ifEmpty { route.name },
                        subtitle = "Artist",
                        imageUrl = a.imageUrl,
                        round = true,
                        onPlay = { play { library.play(a.contextUri, shuffle = false) } },
                        onShuffle = { play { library.play(a.contextUri, shuffle = true) } },
                    )
                }
                if (a.tracks.isNotEmpty()) {
                    item { SectionTitle("Popular") }
                    // popular songs play in the page's own list of them, from the tapped one (by position: no uids)
                    itemsIndexed(a.tracks) { i, t ->
                        TrackRow(t, onLongClick = { menuFor = t }) { play { library.play(a.tracksContextUri, t.uri, t.uid, if (t.uid == null) i else null) } }
                    }
                }
                if (a.albums.isNotEmpty()) item { AlbumShelf("Albums", a.albums, onOpenAlbum) }
            }
        }
    }
}
