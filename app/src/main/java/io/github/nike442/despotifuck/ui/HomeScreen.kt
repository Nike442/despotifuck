package io.github.nike442.despotifuck.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nike442.despotifuck.AppInfo
import io.github.nike442.despotifuck.spotify.PlaylistSummary
import io.github.nike442.despotifuck.ui.home.HomeData
import io.github.nike442.despotifuck.ui.home.HomeTiles
import io.github.nike442.despotifuck.ui.nav.Route
import io.github.nike442.despotifuck.ui.theme.DsfColors
import io.github.nike442.despotifuck.ui.theme.DsfText

@Composable
fun HomeScreen(
    data: HomeData,
    onRetry: () -> Unit,
    onOpen: (Route) -> Unit,
    onSettings: () -> Unit,
    gridState: LazyGridState,
) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(AppInfo.LABEL, style = DsfText.PageHeading, modifier = Modifier.weight(1f))
            TextButton(onClick = onSettings) { Text("···", fontSize = 22.sp, color = DsfColors.Text) }
        }
        val playlists = data.playlists
        // The full-width items have no keys on purpose: the grid keeps its place by position, so the tiles or the
        // note arriving while Home is at its top appear at the top instead of being scrolled up out of sight.
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            data.note?.let { note ->
                item(span = { GridItemSpan(maxLineSpan) }) { RefreshNote(note, onRetry) }
            }
            data.tiles?.takeIf { it.isNotEmpty() }?.let { tiles ->
                item(span = { GridItemSpan(maxLineSpan) }) { HomeTiles(tiles, onOpen, Modifier.padding(top = 8.dp)) }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Your playlists", style = DsfText.SectionHeading, modifier = Modifier.padding(top = 8.dp))
            }
            when (playlists) {
                LoadState.Loading -> item(span = { GridItemSpan(maxLineSpan) }) { Spinner(Modifier.height(200.dp)) }
                is LoadState.Failed -> item(span = { GridItemSpan(maxLineSpan) }) {
                    ErrorBox(playlists.error, onRetry, Modifier.height(240.dp))
                }
                is LoadState.Loaded -> if (playlists.value.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { Text("No playlists yet.", style = DsfText.RowSubtitle) }
                } else {
                    items(playlists.value) { p -> PlaylistTile(p) { onOpen(Route.Playlist(p.uri, p.name)) } }
                }
            }
        }
    }
}

/** The quiet line shown when a refresh failed while the saved Home is on screen. */
@Composable
private fun RefreshNote(note: String, onRetry: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(note, style = DsfText.RowSubtitle, modifier = Modifier.weight(1f))
        TextButton(onClick = onRetry) { Text("Retry", color = DsfColors.Accent) }
    }
}

@Composable
private fun PlaylistTile(p: PlaylistSummary, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Cover(p.imageUrl, Modifier.fillMaxWidth().aspectRatio(1f))
        Text(p.name, style = DsfText.RowTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
