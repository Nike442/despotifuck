package io.github.nike442.despotifuck.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nike442.despotifuck.spotify.CallResult
import io.github.nike442.despotifuck.spotify.SpotifyLibrary
import io.github.nike442.despotifuck.spotify.TrackItem
import io.github.nike442.despotifuck.spotify.TrackPage
import io.github.nike442.despotifuck.ui.theme.DsfColors
import io.github.nike442.despotifuck.ui.theme.DsfShapes
import io.github.nike442.despotifuck.ui.theme.DsfText
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Rows left below the last visible one when the next page starts loading. */
private const val PREFETCH_ROWS = 20

/**
 * A playlist or Liked Songs: header, Play / Shuffle, and the songs, loaded page by page while scrolling.
 * [key] identifies the list (its route); [loadPage] fetches one page.
 */
@Composable
fun TrackListScreen(
    key: Any,
    title: String,
    library: SpotifyLibrary,
    loadPage: suspend (offset: Int, limit: Int) -> CallResult<TrackPage>,
) {
    var pager by remember(key) { mutableStateOf(TrackPager()) }
    var error by remember(key) { mutableStateOf<String?>(null) }
    var attempt by remember(key) { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(key, attempt) {
        error = null
        while (true) {
            // the next offset, once the list is empty or scrolled near its end; waits here when all is loaded
            val next = snapshotFlow {
                val info = listState.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull()?.index
                val nearEnd = pager.total == null || last == null || last >= info.totalItemsCount - PREFETCH_ROWS
                if (nearEnd) pager.nextOffset() else null
            }.filterNotNull().first()
            when (val r = retryWhileStarting { loadPage(next, pager.limit) }) {
                is CallResult.Ok -> {
                    val before = pager
                    pager = pager.append(r.value)
                    if (pager == before) {
                        error = "bad-response" // Spotify answered with another page than asked: stop, don't loop
                        break
                    }
                }
                is CallResult.Failed -> {
                    error = r.error
                    break
                }
            }
        }
    }

    fun play(track: TrackItem?, index: Int?, shuffle: Boolean?) {
        val contextUri = pager.contextUri ?: return
        scope.launch {
            val r = library.play(contextUri, track?.uri, track?.uid, index, shuffle)
            if (r is CallResult.Failed) Toast.makeText(context, ErrorText.of(r.error), Toast.LENGTH_SHORT).show()
        }
    }

    val failed = error
    if (pager.total == null) {
        if (failed != null) ErrorBox(failed, onRetry = { attempt++ }) else Spinner()
        return
    }

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Header(
                title = pager.header?.name ?: title,
                subtitle = listOfNotNull(pager.header?.owner?.takeIf { it.isNotEmpty() }, songCount(pager.total ?: 0)).joinToString(" · "),
                imageUrl = pager.header?.imageUrl,
                onPlay = { play(null, null, shuffle = false) },
                onShuffle = { play(null, null, shuffle = true) },
            )
        }
        // Liked Songs have no uid: the list position is the song's place in the list
        itemsIndexed(pager.items) { i, t -> TrackRow(t) { play(t, if (t.uid == null) i else null, null) } }
        item {
            when {
                failed != null -> ErrorBox(failed, onRetry = { attempt++ })
                pager.nextOffset() != null -> Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = DsfColors.Accent, modifier = Modifier.size(28.dp))
                }
            }
        }
    }
}

@Composable
private fun Header(title: String, subtitle: String, imageUrl: String?, onPlay: () -> Unit, onShuffle: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Cover(imageUrl, Modifier.size(220.dp))
        Text(
            title,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = DsfColors.Text,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(subtitle, style = DsfText.RowSubtitle)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
