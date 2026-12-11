package io.github.nike442.despotifuck.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nike442.despotifuck.ui.theme.DsfColors
import io.github.nike442.despotifuck.ui.theme.DsfShapes
import io.github.nike442.despotifuck.ui.theme.DsfText

/** The top of a playlist, album or artist page: picture ([round] for artists), title, subtitle, Play and Shuffle. */
@Composable
fun ListHeader(
    title: String,
    subtitle: String,
    imageUrl: String?,
    round: Boolean = false,
    showCover: Boolean = true,
    onPlay: (() -> Unit)?,
    onShuffle: (() -> Unit)?,
) {
    Column(
        Modifier.fillMaxWidth().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showCover) Cover(imageUrl, Modifier.size(220.dp), if (round) CircleShape else DsfShapes.Card)
        Text(
            title,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = DsfColors.Text,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle.isNotEmpty()) Text(subtitle, style = DsfText.RowSubtitle, textAlign = TextAlign.Center)
        if (onPlay != null && onShuffle != null) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = onPlay,
                shape = DsfShapes.Pill,
                colors = ButtonDefaults.buttonColors(containerColor = DsfColors.Accent, contentColor = DsfColors.Text),
            ) { Text("Play") }
            OutlinedButton(
                onClick = onShuffle,
                shape = DsfShapes.Pill,
                border = BorderStroke(1.dp, DsfColors.TextSecondary),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = DsfColors.Text),
            ) { Text("Shuffle") }
        }
    }
}
