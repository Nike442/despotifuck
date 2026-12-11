package io.github.nike442.despotifuck.ui.nowplaying

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import io.github.nike442.despotifuck.engine.PositionClock
import io.github.nike442.despotifuck.engine.SpikeStats
import io.github.nike442.despotifuck.lyrics.Lyrics
import io.github.nike442.despotifuck.lyrics.LyricsLoader
import io.github.nike442.despotifuck.lyrics.lineAt
import io.github.nike442.despotifuck.spotify.CallResult
import io.github.nike442.despotifuck.spotify.NamedUri
import io.github.nike442.despotifuck.spotify.PlayerState
import io.github.nike442.despotifuck.spotify.Repeat
import io.github.nike442.despotifuck.spotify.SpotifyLibrary
import io.github.nike442.despotifuck.ui.formatDuration
import io.github.nike442.despotifuck.ui.playlists.SongRef
import io.github.nike442.despotifuck.ui.retryOnce
import io.github.nike442.despotifuck.ui.retryWhileStarting
import io.github.nike442.despotifuck.ui.theme.DsfShapes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class NowPlayingActions(
    val onPrev: () -> Unit,
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onOpenArtist: (NamedUri) -> Unit,
    val onOpenAlbum: (NamedUri) -> Unit,
    /** "+": the song shown in the heading at that moment. */
    val onAddToPlaylist: (SongRef) -> Unit,
    val onClose: () -> Unit,
)

internal val Backdrop = Color(0xFF242228)
internal val Frost = Color(0xB31E1C22)
internal val Grey = Color(0xFFB4AFBA)
internal val Dark = Color(0xFF141216)
internal val SheetColor = Color(0xFF1E1C22)
private const val TICK_MS = 250L

/** Asking Spotify which song plays: up to 3 times, a second apart, until it reports Gecko's song. */
private const val FALLBACK_TRIES = 3
private const val FALLBACK_PAUSE_MS = 1_000L

/** After our own shuffle/repeat change, Spotify's servers need a moment before they report it. */
private const val SETTLE_MS = 1_500L

/**
 * The full-screen player. Opens at once with Gecko's title, artist, cover and position; the exact song's ♡, lyrics
 * and details fill in as they arrive. Nothing here runs while the screen isn't visible.
 * [scope] outlives the screen, so a ♡ tap finishes even if the screen is closed right after.
 */
@Composable
fun NowPlayingScreen(
    stats: SpikeStats,
    art: Bitmap?,
    state: NowPlayingState,
    onState: ((NowPlayingState) -> NowPlayingState) -> Unit,
    library: SpotifyLibrary,
    lyrics: LyricsLoader,
    playlistName: (String) -> String?,
    scope: CoroutineScope,
    a: NowPlayingActions,
) {
    var showLyrics by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showDetails by remember { mutableStateOf(false) }
    var failedVideo by remember { mutableStateOf<String?>(null) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val visible = lifecycle.isAtLeast(Lifecycle.State.STARTED)
    // ---- which song: the page's signal, else Spotify's player state once it reports the song Gecko plays ----
    val songKey = stats.title to stats.artist
    val signal by rememberUpdatedState(stats.trackUri)
    val geckoTitle by rememberUpdatedState(stats.title)
    // only this screen's own ask sets it (not the refresh after a tap, the queue or a rollback)
    var fallback by remember { mutableStateOf<Pair<Pair<String, String>, PlayerState>?>(null) }
    LaunchedEffect(songKey, stats.inAd, visible) {
        onState { it.titled(stats.title).ad(stats.inAd) }
        if (!visible || stats.inAd || stats.title.isEmpty()) return@LaunchedEffect
        repeat(FALLBACK_TRIES) { attempt ->
            if (attempt > 0) {
                if (signal != null) return@LaunchedEffect // the page named the song; no need to ask again
                delay(FALLBACK_PAUSE_MS)
            }
            val r = retryWhileStarting { library.playerState() }
            if (r is CallResult.Ok) {
                onState { it.withPlayer(r.value) }
                if (SongPick.uri(null, r.value, stats.title) != null) {
                    fallback = songKey to r.value
                    return@LaunchedEffect
                }
            }
        }
    }
    val uri = SongPick.uri(stats.trackUri, fallback?.takeIf { it.first == songKey }?.second, stats.title)
    // what's drawn and tapped: worked out now, so the old song's details never show for a frame
    val view = state.song(uri).titled(stats.title).ad(stats.inAd)
    val current by rememberUpdatedState(view)

    // ---- the song's details, each asked once per song (again only if it failed) ----
    LaunchedEffect(uri, visible, stats.inAd) {
        onState { it.song(uri) }
        if (uri == null || !visible || stats.inAd) return@LaunchedEffect
        val s = current.song(uri)
        if (s.liked == null) {
            launch { (retryOnce { library.isLiked(uri) } as? CallResult.Ok)?.let { r -> onState { it.withLiked(uri, r.value) } } }
        }
        if (s.videoUrl == null) {
            launch { (retryOnce { library.canvas(uri) } as? CallResult.Ok)?.let { r -> onState { it.withVideo(uri, r.value) } } }
        }
        if (s.info == null || s.lyrics == null) {
            launch {
                val info = s.info ?: (retryOnce { library.trackInfo(uri) } as? CallResult.Ok)?.value ?: return@launch
                onState { it.withInfo(uri, info) }
                if (info.title != geckoTitle) return@launch // the id is another song's: its lyrics aren't wanted
                if (s.lyrics == null) {
                    val found = lyrics.load(info)
                    onState { it.withLyrics(uri, found) }
                }
            }
        }
    }

    // ---- position: Gecko's last report moved on by the time since; a 250 ms tick only while visible and moving ----
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var dragMs by remember { mutableStateOf<Long?>(null) }
    var held by remember { mutableStateOf<SeekMath.Held?>(null) }
    LaunchedEffect(songKey) {
        dragMs = null
        held = null
    }
    LaunchedEffect(stats.playing, stats.positionAtMs, held, visible) {
        now = SystemClock.elapsedRealtime()
        while (visible && (stats.playing || held != null)) {
            delay(TICK_MS)
            withFrameMillis { } // no frames come while the app is in the background, so the tick sleeps there
            now = SystemClock.elapsedRealtime()
            held?.let { if (now - it.sinceMs >= SeekMath.HOLD_MAX_MS) held = null }
        }
    }
    val estimate = PositionClock.estimate(stats.positionMs, stats.durationMs, stats.playing, now - stats.positionAtMs)
    val shown = SeekMath.shown(estimate, dragMs, held, now)

    // ---- taps ----
    fun refreshPlayerLater() {
        scope.launch {
            delay(SETTLE_MS)
            (library.playerState() as? CallResult.Ok)?.let { r -> onState { it.withPlayer(r.value) } }
        }
    }
    val onShuffle: () -> Unit = {
        val before = current.player
        if (before != null && !current.inAd) {
            onState { it.shuffleTapped() }
            scope.launch {
                when (library.setShuffle(!before.shuffle)) {
                    is CallResult.Ok -> refreshPlayerLater()
                    is CallResult.Failed -> onState { it.playerCommandFailed(before) }
                }
            }
        }
    }
    val onRepeat: () -> Unit = {
        val before = current.player
        if (before != null && !current.inAd) {
            onState { it.repeatTapped() }
            scope.launch {
                when (library.setRepeat(before.repeat.next())) {
                    is CallResult.Ok -> refreshPlayerLater()
                    is CallResult.Failed -> onState { it.playerCommandFailed(before) }
                }
            }
        }
    }
    val onLike: () -> Unit = {
        // decided inside the state change, so a second tap before the screen redraws sends nothing
        var send: NowPlayingState.LikeSend? = null
        val v = current
        onState {
            val (next, s) = it.song(v.uri).titled(v.title).ad(v.inAd).likeTap()
            send = s
            next
        }
        send?.let { s ->
            scope.launch {
                val ok = library.setLiked(s.uri, s.liked) is CallResult.Ok
                onState { it.likeDone(s.uri, ok) }
            }
        }
    }

    // ---- the look ----
    val image = remember(art) { art?.asImageBitmap() }
    var dragY by remember { mutableFloatStateOf(0f) }
    val closeAfterPx = with(LocalDensity.current) { 120.dp.toPx() }
    val swipe = rememberDraggableState { dy -> dragY = (dragY + dy).coerceAtLeast(0f) }
    val details = view.showsSongDetails
    // the wave: the new song's picture and heading together, once its picture has arrived
    val waveNow = Wave(
        Shown(songKey, image, view.videoUrl?.takeIf { details && it != failedVideo }),
        Heading(
            song = songKey,
            title = when {
                stats.inAd -> "Ad (muted)"
                stats.title.isEmpty() -> "Nothing playing"
                else -> stats.title
            },
            artist = stats.artist,
            ref = view.uri?.let { u ->
                view.info?.takeIf { details }?.let { i -> SongRef(u, i.title, i.artists.joinToString(", ") { it.name }, i.imageUrl) }
            },
        ),
    )
    val waveHold = remember { WaveHold(waveNow, songOf = { it.shown.song }, pictureOf = { it.shown.image }) }
    var waited by remember(songKey) { mutableStateOf(false) }
    LaunchedEffect(songKey) {
        delay(WaveHold.ART_WAIT_MS)
        waited = true
    }
    val wave = waveHold.pick(waveNow, waited)

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = dragY }
            .background(Backdrop)
            // nothing under this screen gets the touches
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        FrostedBackdrop(image)
        Column(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .draggable(
                        state = swipe,
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity -> if (dragY > closeAfterPx || velocity > 2_000f) a.onClose() else dragY = 0f },
                    ),
            ) {
                WaveReveal(wave.shown, key = { it.song }, modifier = Modifier.fillMaxSize().fadeOutAtBottom()) { s ->
                    Box(Modifier.fillMaxSize()) {
                        Picture(s.image, Modifier.fillMaxSize())
                        if (s.videoUrl != null) {
                            CanvasVideo(
                                s.videoUrl,
                                onFailed = { failedVideo = s.videoUrl },
                                modifier = Modifier.fillMaxSize(),
                                covered = showLyrics, // no decoding behind the full lyrics
                            )
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(120.dp).background(Brush.verticalGradient(listOf(Color(0x66000000), Color.Transparent))))
                TopBar(
                    onClose = a.onClose,
                    onQueue = { showQueue = true },
                    onMore = { showDetails = true },
                    moreEnabled = details,
                    modifier = Modifier.statusBarsPadding(),
                )
            }
            Column(
                Modifier.fillMaxWidth().weight(1f).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                WaveReveal(wave.heading, key = { it.song }) { hd ->
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = hd.title,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (hd.songButtons) {
                            Spacer(Modifier.width(12.dp))
                            GlassButton(NpIcons.Add, "Add to playlist", onClick = { hd.ref?.let(a.onAddToPlaylist) })
                            Spacer(Modifier.width(8.dp))
                            GlassButton(NpIcons.Lyrics, "Lyrics", onClick = { showLyrics = true })
                        }
                    }
                    Text(hd.artist, fontSize = 17.sp, color = Grey, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                }
                LyricPill(if (details) lyricLine(view.lyrics, shown) else null, onClick = { showLyrics = true })
                Column {
                    SeekBar(
                        positionMs = shown,
                        durationMs = stats.durationMs,
                        onDrag = { dragMs = it },
                        onRelease = { ms ->
                            dragMs = null
                            held = SeekMath.Held(ms, SystemClock.elapsedRealtime())
                            a.onSeek(ms)
                        },
                    )
                    Row(Modifier.fillMaxWidth()) {
                        Text(formatDuration(shown), fontSize = 12.sp, color = Grey)
                        Spacer(Modifier.weight(1f))
                        Text(formatDuration(stats.durationMs), fontSize = 12.sp, color = Grey)
                    }
                }
                Controls(stats.playing, a)
                Pill(view, onShuffle, onRepeat, onLike)
            }
        }
        // gated on "not an ad" only, so it stays open (loading) across a song change instead of blinking
        AnimatedVisibility(visible = showLyrics && !stats.inAd, enter = fadeIn() + slideInVertically { it / 6 }, exit = fadeOut()) {
            LyricsView(
                stats.title, stats.artist, image, view.lyrics.takeIf { details }, shown,
                onClose = { showLyrics = false },
                onLine = { ms ->
                    // what the seek bar's release does, and a paused song starts playing from there
                    held = SeekMath.Held(ms, SystemClock.elapsedRealtime())
                    a.onSeek(ms)
                    if (!stats.playing) a.onPlayPause()
                },
            )
        }
    }
    if (showQueue) {
        QueueSheet(
            state = view,
            song = songKey,
            nowTitle = if (stats.inAd) "Ad (muted)" else stats.title,
            nowArtist = stats.artist,
            nowImage = image,
            library = library,
            playlistName = playlistName,
            onPlayer = { p -> onState { it.withPlayer(p) } },
            onDismiss = { showQueue = false },
        )
    }
    if (showDetails && !stats.inAd) {
        DetailsSheet(
            info = view.info.takeIf { details },
            title = stats.title,
            artist = stats.artist,
            image = image,
            onOpenAlbum = {
                showDetails = false
                a.onOpenAlbum(it)
            },
            onOpenArtist = {
                showDetails = false
                a.onOpenArtist(it)
            },
            onDismiss = { showDetails = false },
        )
    }
}

/** The cover, blurred over the whole screen under a grey frost. */
@Composable
internal fun FrostedBackdrop(image: ImageBitmap?) {
    if (image != null) {
        Image(image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().blur(60.dp))
    }
    Box(Modifier.fillMaxSize().background(Frost))
}

/** What the wave uncovers when the song changes: the picture (cover, or the moving video) and the heading. */
private data class Shown(val song: Any?, val image: ImageBitmap?, val videoUrl: String?)

/** [ref]: the confirmed song the heading shows; null during ads and before the song is confirmed. */
private data class Heading(val song: Any?, val title: String, val artist: String, val ref: SongRef?) {
    /** "+" and lyrics: only for a confirmed song. */
    val songButtons: Boolean get() = ref != null
}

private data class Wave(val shown: Shown, val heading: Heading)

/** The words under the artist: the line being sung, the first one before it starts, or a note. Null: no pill. */
private fun lyricLine(lyrics: Lyrics?, positionMs: Long): String? = when (lyrics) {
    null -> "" // still loading
    Lyrics.None -> "No lyrics for this song"
    is Lyrics.Found -> {
        val text = lyrics.text
        if (text.synced) {
            val words = text.lines.getOrNull(text.lineAt(positionMs).coerceAtLeast(0))?.text ?: ""
            words.ifBlank { "♪" }
        } else {
            text.lines.firstOrNull { it.text.isNotBlank() }?.text ?: ""
        }
    }
}

private fun Modifier.fadeOutAtBottom(): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(0.55f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    }

@Composable
private fun Picture(image: ImageBitmap?, modifier: Modifier) {
    if (image != null) {
        Image(image, null, contentScale = ContentScale.Crop, modifier = modifier)
    } else {
        Box(modifier.background(Dark), contentAlignment = Alignment.Center) {
            Text("♪", fontSize = 64.sp, color = Grey)
        }
    }
}

@Composable
private fun TopBar(onClose: () -> Unit, onQueue: () -> Unit, onMore: () -> Unit, moreEnabled: Boolean, modifier: Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClose).semantics { contentDescription = "Close" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(NpIcons.Down, null, tint = Color.White, modifier = Modifier.size(30.dp))
        }
        Text(
            "Now Playing",
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        GlassButton(NpIcons.Queue, "Queue", onQueue)
        Spacer(Modifier.width(8.dp))
        GlassButton(NpIcons.More, "Song details", onMore, enabled = moreEnabled)
    }
}

@Composable
fun GlassButton(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.16f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = if (enabled) 1f else 0.4f), modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun LyricPill(text: String?, onClick: () -> Unit) {
    if (text == null) {
        Spacer(Modifier.height(44.dp))
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(DsfShapes.Pill)
            .background(Color.White.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            fontSize = 15.sp,
            color = Color.White.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text("›", fontSize = 20.sp, color = Grey)
    }
}

@Composable
private fun Controls(playing: Boolean, a: NowPlayingActions) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        PlainButton(NpIcons.Prev, "Previous", a.onPrev)
        Box(
            Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(Color.White)
                .clickable(onClick = a.onPlayPause)
                .semantics { contentDescription = if (playing) "Pause" else "Play" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (playing) NpIcons.Pause else NpIcons.Play, null, tint = Dark, modifier = Modifier.size(40.dp))
        }
        PlainButton(NpIcons.Next, "Next", a.onNext)
    }
}

@Composable
private fun PlainButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(56.dp).clip(CircleShape).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(38.dp))
    }
}

/** shuffle | repeat | ♡ — a part that's on gets a white background and a dark icon. */
@Composable
private fun Pill(state: NowPlayingState, onShuffle: () -> Unit, onRepeat: () -> Unit, onLike: () -> Unit) {
    val player = state.player
    val canChange = player != null && !state.inAd
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(DsfShapes.Pill).background(Color.White.copy(alpha = 0.12f)).padding(4.dp),
    ) {
        PillPart(NpIcons.Shuffle, "Shuffle", on = player?.shuffle == true, enabled = canChange, onClick = onShuffle)
        val repeat = player?.repeat ?: Repeat.OFF
        PillPart(
            if (repeat == Repeat.TRACK) NpIcons.RepeatOne else NpIcons.Repeat,
            when (repeat) {
                Repeat.OFF -> "Repeat off"
                Repeat.CONTEXT -> "Repeat all"
                Repeat.TRACK -> "Repeat one"
            },
            on = repeat != Repeat.OFF,
            enabled = canChange,
            onClick = onRepeat,
        )
        if (!state.inAd) {
            PillPart(
                if (state.liked == true) NpIcons.Heart else NpIcons.HeartOutline,
                if (state.liked == true) "Remove from Liked Songs" else "Save to Liked Songs",
                on = false,
                enabled = state.showsSongDetails && state.liked != null && !state.likeBusy,
                onClick = onLike,
            )
        }
    }
}

@Composable
private fun RowScope.PillPart(icon: ImageVector, label: String, on: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(24.dp))
            .background(if (on) Color.White else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics {
                contentDescription = label
                stateDescription = if (on) "On" else "Off"
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = (if (on) Dark else Color.White).copy(alpha = if (enabled) 1f else 0.4f), modifier = Modifier.size(22.dp))
    }
}
