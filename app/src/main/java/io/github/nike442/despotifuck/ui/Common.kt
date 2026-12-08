package io.github.nike442.despotifuck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.nike442.despotifuck.ui.theme.DsfColors
import io.github.nike442.despotifuck.ui.theme.DsfShapes
import io.github.nike442.despotifuck.ui.theme.DsfText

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
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = DsfColors.Accent)
    }
}

/** A failed load: the error in plain words and a Retry button. */
@Composable
fun ErrorBox(error: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(ErrorText.of(error), style = DsfText.RowTitle, textAlign = TextAlign.Center)
        Button(onClick = onRetry, colors = ButtonDefaults.buttonColors(containerColor = DsfColors.Accent)) { Text("Retry") }
    }
}
