package io.github.nike442.despotifuck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.nike442.despotifuck.ui.theme.DsfColors
import io.github.nike442.despotifuck.ui.theme.DsfShapes
import io.github.nike442.despotifuck.ui.theme.DsfText
import io.github.nike442.despotifuck.ui.theme.frostCard

/** A cover image, or a ♪ placeholder when there is none. */
@Composable
fun Cover(url: String?, modifier: Modifier = Modifier, shape: Shape = DsfShapes.Card) {
    Box(modifier.clip(shape).background(DsfColors.Card), contentAlignment = Alignment.Center) {
        if (url == null) {
            Text("♪", color = DsfColors.TextSecondary, fontSize = 22.sp)
        } else {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
fun Spinner(modifier: Modifier = Modifier) {
    val starting = LocalStarting.current
    Column(
        modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = DsfColors.Accent)
        if (starting) Text("Starting Spotify…", style = DsfText.RowSubtitle)
    }
}

/** True while the engine hasn't said yet whether Spotify is logged in (the first seconds after the app starts). */
val LocalStarting = compositionLocalOf { false }

/**
 * A failed load: the error in plain words and Retry, on a frosted card. While [retrying], Retry shows a small
 * spinner and ignores taps (for screens that keep the card up while they ask again).
 */
@Composable
fun ErrorBox(error: String, onRetry: () -> Unit, modifier: Modifier = Modifier, retrying: Boolean = false) {
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 360.dp).frostCard(RoundedCornerShape(20.dp)).padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(ErrorText.of(error), style = DsfText.RowTitle, textAlign = TextAlign.Center)
            Button(
                onClick = { if (!retrying) onRetry() },
                colors = ButtonDefaults.buttonColors(containerColor = DsfColors.Accent),
            ) {
                if (retrying) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                else Text("Retry")
            }
        }
    }
}
