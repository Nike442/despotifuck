package io.github.nike442.despotifuck.ui.nowplaying

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nike442.despotifuck.lyrics.Lyrics
import io.github.nike442.despotifuck.lyrics.LyricsSource
import io.github.nike442.despotifuck.lyrics.lineAt
import io.github.nike442.despotifuck.ui.Spinner

/** Full lyrics over Now Playing: the line being sung in white, the list following the song. ⌄ or Back closes. */
@Composable
fun LyricsView(
    title: String,
    artist: String,
    image: ImageBitmap?,
    lyrics: Lyrics?,
    positionMs: Long,
    onClose: () -> Unit,
    onLine: (Long) -> Unit,
) {
    BackHandler(onBack = onClose)
    Box(
        Modifier
            .fillMaxSize()
            .background(Backdrop)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        FrostedBackdrop(image)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClose).semantics { contentDescription = "Close lyrics" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(NpIcons.Down, null, tint = Color.White, modifier = Modifier.size(30.dp))
                }
                Column(Modifier.weight(1f).padding(start = 8.dp)) {
                    Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(artist, fontSize = 13.sp, color = Grey, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            when (lyrics) {
                null -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { Spinner() }
                Lyrics.None -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text("No lyrics for this song", fontSize = 16.sp, color = Grey)
                }
                is Lyrics.Found -> LyricsList(lyrics, positionMs, onLine, Modifier.fillMaxWidth().weight(1f))
            }
        }
    }
}

@Composable
private fun LyricsList(found: Lyrics.Found, positionMs: Long, onLine: (Long) -> Unit, modifier: Modifier) {
    val text = found.text
    val current = text.lineAt(positionMs)
    val listState = rememberLazyListState()
    var lastHand by remember { mutableStateOf<Long?>(null) }
    val handScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) lastHand = SystemClock.elapsedRealtime()
                return Offset.Zero
            }
        }
    }
    BoxWithConstraints(modifier) {
        // synced: the line being sung sits about a third from the top
        val top = if (text.synced) maxHeight / 3 else 16.dp
        val bottom = if (text.synced) maxHeight - maxHeight / 3 else 24.dp
        LaunchedEffect(current) {
            if (text.synced && current >= 0 && NowPlayingText.follow(lastHand, SystemClock.elapsedRealtime())) {
                listState.animateScrollToItem(current)
            }
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = top, bottom = bottom),
            modifier = Modifier.fillMaxSize().nestedScroll(handScroll),
        ) {
            itemsIndexed(text.lines) { i, line ->
                val now = text.synced && i == current
                // M6: a timed line is a place to jump to, like Spotify's; plain lyrics can't be tapped
                val target = NowPlayingText.tapTarget(text, i)
                val tap = if (target != null) Modifier.fillMaxWidth().clickable { onLine(target) } else Modifier
                Text(
                    line.text.ifBlank { if (text.synced) "♪" else "" },
                    fontSize = 24.sp,
                    fontWeight = if (now) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (!text.synced || now) Color.White else Color.White.copy(alpha = 0.45f),
                    modifier = tap.padding(vertical = 8.dp),
                )
            }
            if (found.source == LyricsSource.LRCLIB) {
                item { Text("Lyrics from LRCLIB", fontSize = 12.sp, color = Grey, modifier = Modifier.padding(top = 24.dp)) }
            }
        }
    }
}
