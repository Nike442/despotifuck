package io.github.nike442.despotifuck.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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

/**
 * One song: cover, title, artists, length (or [trailing] in its place). Songs that can't play (local files,
 * unavailable) are grey and don't play, but a long press ([onLongClick], the song's menu) still works on them.
 */
@Composable
fun TrackRow(
    track: TrackItem,
    onLongClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val gestures = when {
        onLongClick != null -> Modifier.combinedClickable(
            onClickLabel = if (track.playable) "Play" else null,
            onLongClickLabel = "Song menu",
            onLongClick = onLongClick,
            onClick = { if (track.playable) onClick() },
        )
        track.playable -> Modifier.clickable(onClick = onClick)
        else -> Modifier
    }
    Row(
        Modifier.fillMaxWidth().then(gestures).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fade = Modifier.alpha(if (track.playable) 1f else 0.4f)
        Cover(track.imageUrl, fade.size(48.dp), RoundedCornerShape(8.dp))
        Column(fade.weight(1f).padding(horizontal = 12.dp)) {
            Text(track.title, style = DsfText.RowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artists.joinToString(", "), style = DsfText.RowSubtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) trailing() else Text(formatDuration(track.durationMs), style = DsfText.RowSubtitle, modifier = fade)
    }
}
