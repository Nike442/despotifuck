package io.github.nike442.despotifuck.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nike442.despotifuck.spotify.AlbumSummary
import io.github.nike442.despotifuck.spotify.ArtistSummary
import io.github.nike442.despotifuck.spotify.PlaylistSummary
import io.github.nike442.despotifuck.ui.theme.DsfShapes
import io.github.nike442.despotifuck.ui.theme.DsfText

private val TILE = 140.dp

/** A section heading inside a page ("Popular", "Songs", "Albums"…). */
@Composable
fun SectionTitle(text: String) {
    Text(text, style = DsfText.SectionHeading, modifier = Modifier.padding(start = 16.dp, top = 20.dp, end = 16.dp, bottom = 8.dp))
}

@Composable
fun AlbumShelf(title: String, albums: List<AlbumSummary>, onOpen: (AlbumSummary) -> Unit) = Shelf(title) {
    items(albums) { a -> Tile(a.name, albumSubtitle(a.artists, a.year), a.imageUrl, round = false) { onOpen(a) } }
}

@Composable
fun ArtistShelf(title: String, artists: List<ArtistSummary>, onOpen: (ArtistSummary) -> Unit) = Shelf(title) {
    items(artists) { a -> Tile(a.name, "", a.imageUrl, round = true) { onOpen(a) } }
}

@Composable
fun PlaylistShelf(title: String, playlists: List<PlaylistSummary>, onOpen: (PlaylistSummary) -> Unit) = Shelf(title) {
    items(playlists) { p -> Tile(p.name, p.owner, p.imageUrl, round = false) { onOpen(p) } }
}

/** A heading and a row of tiles that scrolls sideways. */
@Composable
private fun Shelf(title: String, content: LazyListScope.() -> Unit) {
    Column {
        SectionTitle(title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
private fun Tile(name: String, subtitle: String, imageUrl: String?, round: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.width(TILE).clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Cover(imageUrl, Modifier.size(TILE), if (round) CircleShape else DsfShapes.Card)
        Text(
            name,
            style = DsfText.RowTitle,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (round) TextAlign.Center else TextAlign.Start,
        )
        if (subtitle.isNotEmpty()) Text(subtitle, style = DsfText.RowSubtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
