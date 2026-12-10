package io.github.nike442.despotifuck.ui.nowplaying

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nike442.despotifuck.spotify.CallResult
import io.github.nike442.despotifuck.spotify.PlayerState
import io.github.nike442.despotifuck.spotify.SpotifyLibrary
import io.github.nike442.despotifuck.spotify.TrackInfo
import io.github.nike442.despotifuck.ui.Cover
import io.github.nike442.despotifuck.ui.LoadState
import io.github.nike442.despotifuck.ui.Spinner
import io.github.nike442.despotifuck.ui.theme.DsfShapes
import io.github.nike442.despotifuck.ui.toLoadState

/**
 * "Next up": what's playing from, the playing song, then the songs coming next (look only in M3). Opening it asks
 * Spotify for the player state again, then names the upcoming songs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(
    state: NowPlayingState,
    song: Any?,
    nowTitle: String,
    nowArtist: String,
    nowImage: ImageBitmap?,
    library: SpotifyLibrary,
    playlistName: (String) -> String?,
    onPlayer: (PlayerState) -> Unit,
    onDismiss: () -> Unit,
) {
    var names by remember { mutableStateOf<LoadState<List<TrackInfo>>>(LoadState.Loading) }
    // asked again when the song changes while the sheet is open
    LaunchedEffect(song) {
        val fresh = (library.playerState() as? CallResult.Ok)?.value
        if (fresh != null) onPlayer(fresh)
        val player = fresh ?: state.player
        names = when {
            player == null -> LoadState.Failed("no-player")
            player.next.isEmpty() -> LoadState.Loaded(emptyList())
            else -> library.tracksInfo(player.next).toLoadState()
        }
    }
    val player = state.player
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = SheetColor, contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Text("Next up", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(NowPlayingText.linedUp(player?.next?.size ?: 0), fontSize = 14.sp, color = Grey)
            val label = NowPlayingText.contextLabel(player?.context, player?.context?.uri?.let(playlistName))
            if (label != null) {
                Text(
                    "Playing from $label",
                    fontSize = 13.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .clip(DsfShapes.Pill)
                        .background(Color.White.copy(alpha = 0.12f))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
        LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 12.dp)) {
            item {
                QueueRow(state.info?.imageUrl, nowImage, state.info?.title ?: nowTitle, nowArtist, highlighted = true)
            }
            when (val n = names) {
                LoadState.Loading -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { Spinner() } }
                is LoadState.Failed -> item {
                    Text("Couldn't load the queue", color = Grey, modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp))
                }
                is LoadState.Loaded -> items(n.value) { t ->
                    QueueRow(t.imageUrl, null, t.title, t.artists.joinToString(", ") { it.name }, highlighted = false)
                }
            }
        }
    }
}

@Composable
private fun QueueRow(imageUrl: String?, image: ImageBitmap?, title: String, subtitle: String, highlighted: Boolean) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (highlighted) Color.White.copy(alpha = 0.10f) else Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (imageUrl == null && image != null) {
            Image(image, null, contentScale = ContentScale.Crop, modifier = Modifier.size(48.dp).clip(shape))
        } else {
            Cover(imageUrl, Modifier.size(48.dp), shape)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                title,
                fontSize = 16.sp,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Normal,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(subtitle, fontSize = 13.sp, color = Grey, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
