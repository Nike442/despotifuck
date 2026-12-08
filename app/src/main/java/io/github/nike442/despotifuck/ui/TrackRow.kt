package io.github.nike442.despotifuck.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.nike442.despotifuck.spotify.TrackItem
import io.github.nike442.despotifuck.ui.theme.DsfText

/** One song: cover, title, artists, length. Songs that can't play (local files, unavailable) are grey and inert. */
@Composable
fun TrackRow(track: TrackItem, onClick: () -> Unit) {
    val tap = if (track.playable) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        Modifier.fillMaxWidth().then(tap).alpha(if (track.playable) 1f else 0.4f).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(track.imageUrl, Modifier.size(48.dp), RoundedCornerShape(8.dp))
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(track.title, style = DsfText.RowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artists.joinToString(", "), style = DsfText.RowSubtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(formatDuration(track.durationMs), style = DsfText.RowSubtitle)
    }
}
