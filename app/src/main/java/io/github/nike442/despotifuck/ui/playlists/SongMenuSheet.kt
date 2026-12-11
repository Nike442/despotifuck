package io.github.nike442.despotifuck.ui.playlists

import androidx.compose.foundation.clickable
import io.github.nike442.despotifuck.ui.theme.frosted
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nike442.despotifuck.spotify.SpotifyLibrary
import io.github.nike442.despotifuck.spotify.TrackInfo
import io.github.nike442.despotifuck.spotify.TrackItem
import io.github.nike442.despotifuck.ui.Cover
import io.github.nike442.despotifuck.ui.LoadState
import io.github.nike442.despotifuck.ui.nav.Route
import io.github.nike442.despotifuck.ui.nowplaying.Grey
import io.github.nike442.despotifuck.ui.toLoadState

/** What a song row's long-press menu needs from the app: the playlist changes, the "+" sheet, and opening pages. */
class SongActions(
    val edits: PlaylistEdits,
    val onAddToPlaylist: (SongRef) -> Unit,
    val onOpen: (Route) -> Unit,
)

fun TrackItem.ref(): SongRef = SongRef(uri, title, artists.joinToString(", "), imageUrl)

/**
 * The long-press menu for [track]: [items] in order. Go to artist / album wait for the song's details and are left
 * out if they can't load; with several artists, Go to artist lists them here. Every pick closes the menu.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongMenuSheet(
    track: TrackItem,
    items: List<MenuItem>,
    library: SpotifyLibrary,
    onPick: (MenuItem) -> Unit,
    onOpen: (Route) -> Unit,
    onDismiss: () -> Unit,
) {
    val needsInfo = MenuItem.GoToArtist in items || MenuItem.GoToAlbum in items
    var info by remember(track.uri) { mutableStateOf<LoadState<TrackInfo>>(LoadState.Loading) }
    var choosingArtist by remember(track.uri) { mutableStateOf(false) }
    LaunchedEffect(track.uri) { if (needsInfo) info = library.trackInfo(track.uri).toLoadState() }

    fun open(route: Route) {
        onDismiss()
        onOpen(route)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.frosted(BottomSheetDefaults.ExpandedShape),
        containerColor = Color.Transparent,
        contentColor = Color.White,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(track.imageUrl, Modifier.size(56.dp), RoundedCornerShape(8.dp))
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(track.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track.artists.joinToString(", "), fontSize = 14.sp, color = Grey, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            val loaded = (info as? LoadState.Loaded)?.value
            if (choosingArtist && loaded != null) {
                Text("Go to artist", fontSize = 14.sp, color = Grey, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                loaded.artists.forEach { a -> MenuRow(a.name, enabled = true) { open(Route.Artist(a.uri, a.name)) } }
                return@Column
            }
            items.forEach { item ->
                when (item) {
                    MenuItem.AddToPlaylist -> MenuRow("Add to playlist", enabled = true) {
                        onDismiss()
                        onPick(item)
                    }
                    MenuItem.RemoveFromPlaylist -> MenuRow("Remove from this playlist", enabled = true) {
                        onDismiss()
                        onPick(item)
                    }
                    MenuItem.RemoveFromLiked -> MenuRow("Remove from Liked Songs", enabled = true) {
                        onDismiss()
                        onPick(item)
                    }
                    MenuItem.GoToArtist -> if (info !is LoadState.Failed && loaded?.artists?.isEmpty() != true) {
                        MenuRow("Go to artist", enabled = loaded != null) {
                            val artists = loaded?.artists.orEmpty()
                            if (artists.size == 1) open(Route.Artist(artists[0].uri, artists[0].name)) else choosingArtist = true
                        }
                    }
                    MenuItem.GoToAlbum -> if (info !is LoadState.Failed && loaded?.album?.uri?.isEmpty() != true) {
                        MenuRow("Go to album", enabled = loaded != null) {
                            loaded?.album?.let { open(Route.Album(it.uri, it.name)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(label: String, enabled: Boolean, onClick: () -> Unit) {
    Text(
        label,
        fontSize = 16.sp,
        color = if (enabled) Color.White else Grey.copy(alpha = 0.5f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(horizontal = 20.dp, vertical = 15.dp),
    )
}
