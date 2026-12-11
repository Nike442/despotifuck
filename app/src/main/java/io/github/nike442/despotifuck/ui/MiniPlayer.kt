package io.github.nike442.despotifuck.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nike442.despotifuck.ui.theme.DsfColors
import io.github.nike442.despotifuck.ui.theme.PanelColors
import io.github.nike442.despotifuck.ui.theme.frosted
import io.github.nike442.despotifuck.ui.theme.DsfText

/** The pill above the tabs: what's playing, with previous / play-pause / next. */
@Composable
fun MiniPlayer(
    title: String,
    artist: String,
    playing: Boolean,
    art: Bitmap?,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().frosted(RoundedCornerShape(16.dp)).clickable(onClickLabel = "Open Now Playing", onClick = onOpen).padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val artShape = RoundedCornerShape(22.dp)
        if (art != null) {
            Image(
                bitmap = art.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(44.dp).clip(artShape),
            )
        } else {
            Box(Modifier.size(44.dp).clip(artShape).background(DsfColors.Background), contentAlignment = Alignment.Center) {
                Text("♪", color = DsfColors.TextSecondary)
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(title, style = DsfText.RowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(artist, style = DsfText.RowSubtitle.copy(color = Color(PanelColors.SECONDARY)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Control("⏮", "Previous", onPrev)
        Control(if (playing) "⏸" else "▶", if (playing) "Pause" else "Play", onPlayPause)
        Control("⏭", "Next", onNext)
    }
}

@Composable
private fun Control(glyph: String, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.semantics { contentDescription = label }) {
        Text(glyph, fontSize = 20.sp, color = DsfColors.Text)
    }
}
