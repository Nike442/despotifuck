package io.github.nike442.despotifuck.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nike442.despotifuck.spotify.HomeTile
import io.github.nike442.despotifuck.spotify.TileKind
import io.github.nike442.despotifuck.ui.Cover
import io.github.nike442.despotifuck.ui.nav.Route
import io.github.nike442.despotifuck.ui.nowplaying.NpIcons
import io.github.nike442.despotifuck.ui.theme.DsfText

/** The page a Home tile opens (it never starts playing by itself). */
fun routeFor(t: HomeTile): Route = when (t.kind) {
    TileKind.Playlist -> Route.Playlist(t.uri, t.name)
    TileKind.Album -> Route.Album(t.uri, t.name)
    TileKind.Artist -> Route.Artist(t.uri, t.name)
    TileKind.Liked -> Route.Liked
}

private val TileShape = RoundedCornerShape(8.dp)
private val TileHeight = 52.dp

/** Spotify's Home tiles: two columns, up to three rows, no heading. Nothing at all when there are none. */
@Composable
fun HomeTiles(tiles: List<HomeTile>, onOpen: (Route) -> Unit, modifier: Modifier = Modifier) {
    if (tiles.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { t -> Tile(t, Modifier.weight(1f)) { onOpen(routeFor(t)) } }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Tile(t: HomeTile, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(TileHeight).clip(TileShape).background(Color.White.copy(alpha = 0.09f)).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val cover = Modifier.fillMaxHeight().aspectRatio(1f)
        if (t.kind == TileKind.Liked) LikedCover(cover) else Cover(t.imageUrl, cover, RoundedCornerShape(0.dp))
        Text(
            t.name, style = DsfText.RowTitle, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp).fillMaxWidth(),
        )
    }
}

/** Liked Songs has no picture from Spotify: a heart on Spotify's violet-to-mint wash. */
@Composable
fun LikedCover(modifier: Modifier = Modifier) {
    Box(
        modifier.background(Brush.linearGradient(listOf(Color(0xFF450AF5), Color(0xFFC4EFD9)))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(NpIcons.Heart, null, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}
