package io.github.nike442.despotifuck.ui.nowplaying

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nike442.despotifuck.spotify.NamedUri
import io.github.nike442.despotifuck.spotify.TrackInfo
import io.github.nike442.despotifuck.ui.Cover
import io.github.nike442.despotifuck.ui.Spinner
import io.github.nike442.despotifuck.ui.formatDuration

/** The song's details (···): cover, title, artists, length, and links to its album and artists. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailsSheet(
    info: TrackInfo?,
    title: String,
    artist: String,
    image: ImageBitmap?,
    onOpenAlbum: (NamedUri) -> Unit,
    onOpenArtist: (NamedUri) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SheetColor,
        contentColor = Color.White,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val shape = RoundedCornerShape(10.dp)
                if (info?.imageUrl == null && image != null) {
                    Image(image, null, contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp).clip(shape))
                } else {
                    Cover(info?.imageUrl, Modifier.size(64.dp), shape)
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(info?.title ?: title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        info?.artists?.joinToString(", ") { it.name } ?: artist,
                        fontSize = 14.sp,
                        color = Grey,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (info == null) {
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { Spinner() }
            } else {
                DetailRow("Duration", formatDuration(info.durationMs), onClick = null)
                if (info.album.uri.isNotEmpty()) DetailRow("Album", info.album.name) { onOpenAlbum(info.album) }
                info.artists.forEach { a -> DetailRow("Artist", a.name) { onOpenArtist(a) } }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, onClick: (() -> Unit)?) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 15.sp, color = Grey, modifier = Modifier.width(96.dp))
        Text(value, fontSize = 15.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (onClick != null) Text("›", fontSize = 20.sp, color = Grey)
    }
}
