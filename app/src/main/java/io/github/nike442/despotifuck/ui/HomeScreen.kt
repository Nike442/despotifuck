package io.github.nike442.despotifuck.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nike442.despotifuck.AppInfo
import io.github.nike442.despotifuck.spotify.PlaylistSummary
import io.github.nike442.despotifuck.ui.theme.DsfColors
import io.github.nike442.despotifuck.ui.theme.DsfText

@Composable
fun HomeScreen(
    playlists: LoadState<List<PlaylistSummary>>,
    onRetry: () -> Unit,
    onOpen: (PlaylistSummary) -> Unit,
    onDebug: () -> Unit,
    gridState: LazyGridState,
) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(AppInfo.LABEL, style = DsfText.PageHeading, modifier = Modifier.weight(1f))
            OverflowMenu(onDebug)
        }
        Text("Your playlists", style = DsfText.SectionHeading, modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp))
        when (playlists) {
            LoadState.Loading -> Spinner()
            is LoadState.Failed -> ErrorBox(playlists.error, onRetry)
            is LoadState.Loaded -> if (playlists.value.isEmpty()) {
                Text("No playlists yet.", style = DsfText.RowSubtitle, modifier = Modifier.padding(16.dp))
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    state = gridState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(playlists.value) { p -> PlaylistTile(p) { onOpen(p) } }
                }
            }
        }
    }
}

@Composable
private fun PlaylistTile(p: PlaylistSummary, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Cover(p.imageUrl, Modifier.fillMaxWidth().aspectRatio(1f))
        Text(p.name, style = DsfText.RowTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** The ··· menu (Debug). */
@Composable
private fun OverflowMenu(onDebug: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text("···", fontSize = 22.sp, color = DsfColors.Text) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Debug") }, onClick = {
                open = false
                onDebug()
            })
        }
    }
}
