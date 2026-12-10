package io.github.nike442.despotifuck.ui.playlists

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nike442.despotifuck.spotify.TrackItem
import io.github.nike442.despotifuck.ui.TrackRow
import io.github.nike442.despotifuck.ui.nowplaying.NpIcons
import io.github.nike442.despotifuck.ui.theme.DsfColors
import io.github.nike442.despotifuck.ui.theme.DsfText

/**
 * "Recommended songs" under one of Niko's playlists: Spotify's suggestions, each with ⊕ (add to this playlist);
 * a tap plays the song, a long press opens its menu; Refresh brings new ones. The state lives in the list screen
 * (a list's rows forget their own state when scrolled away).
 */
@Composable
fun SuggestionsSection(
    s: Suggestions,
    loading: Boolean,
    onAdd: (TrackItem) -> Unit,
    onPlay: (TrackItem) -> Unit,
    onMenu: (TrackItem) -> Unit,
    onRefresh: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 28.dp)) {
        Text("Recommended songs", style = DsfText.SectionHeading, modifier = Modifier.padding(horizontal = 16.dp))
        Text(
            "Based on what's in this playlist",
            style = DsfText.RowSubtitle,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 8.dp),
        )
        s.tracks.orEmpty().forEach { t ->
            val busy = t.uri in s.busy
            TrackRow(
                t,
                onLongClick = { onMenu(t) },
                trailing = {
                    IconButton(onClick = { onAdd(t) }, enabled = !busy) {
                        if (busy) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = DsfColors.Accent, strokeWidth = 2.dp)
                        } else {
                            Icon(NpIcons.AddCircle, "Add to this playlist", tint = DsfColors.TextSecondary)
                        }
                    }
                },
            ) { onPlay(t) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (s.failed) {
                Text("Couldn't load suggestions", style = DsfText.RowSubtitle, modifier = Modifier.weight(1f).padding(start = 16.dp))
            } else {
                Box(Modifier.weight(1f))
            }
            if (loading) {
                CircularProgressIndicator(Modifier.padding(end = 28.dp).size(22.dp), color = DsfColors.Accent, strokeWidth = 2.dp)
            } else {
                TextButton(onClick = onRefresh, modifier = Modifier.padding(end = 8.dp)) {
                    Text(if (s.failed) "Retry" else "Refresh", color = DsfColors.Accent)
                }
            }
        }
    }
}
