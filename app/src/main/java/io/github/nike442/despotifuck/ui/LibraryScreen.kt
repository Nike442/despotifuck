package io.github.nike442.despotifuck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nike442.despotifuck.spotify.PlaylistSummary
import io.github.nike442.despotifuck.ui.theme.DsfColors
import io.github.nike442.despotifuck.ui.theme.LocalBottomInset
import io.github.nike442.despotifuck.ui.theme.DsfShapes
import io.github.nike442.despotifuck.ui.theme.DsfText

/** Library: "Playlists" (the list below) and "Liked Songs" (opens its own screen). */
@Composable
fun LibraryScreen(
    playlists: LoadState<List<PlaylistSummary>>,
    onRetry: () -> Unit,
    onOpen: (PlaylistSummary) -> Unit,
    onLiked: () -> Unit,
    listState: LazyListState,
) {
    Column(Modifier.fillMaxSize()) {
        Text("Library", style = DsfText.PageHeading, modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp))
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Playlists", selected = true) {}
            Chip("Liked Songs", selected = false, onClick = onLiked)
        }
        when (playlists) {
            LoadState.Loading -> Spinner()
            is LoadState.Failed -> ErrorBox(playlists.error, onRetry)
            is LoadState.Loaded -> LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 16.dp + LocalBottomInset.current)) {
                items(playlists.value) { p -> PlaylistRow(p) { onOpen(p) } }
            }
        }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = DsfText.RowTitle,
        color = if (selected) DsfColors.Background else DsfColors.Text,
        modifier = Modifier
            .clip(DsfShapes.Pill)
            .background(if (selected) DsfColors.Accent else DsfColors.Card)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun PlaylistRow(p: PlaylistSummary, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(p.imageUrl, Modifier.size(56.dp), RoundedCornerShape(8.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(p.name, style = DsfText.RowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(p.owner, style = DsfText.RowSubtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
