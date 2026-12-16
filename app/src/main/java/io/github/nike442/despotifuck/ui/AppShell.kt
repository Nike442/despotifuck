package io.github.nike442.despotifuck.ui

import android.content.Context
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.RectangleShape
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import io.github.nike442.despotifuck.ui.theme.LocalBottomInset
import io.github.nike442.despotifuck.ui.theme.LocalHaze
import io.github.nike442.despotifuck.ui.theme.frosted
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nike442.despotifuck.engine.SpikeStats
import io.github.nike442.despotifuck.lyrics.LrcLib
import io.github.nike442.despotifuck.lyrics.LyricsLoader
import io.github.nike442.despotifuck.spotify.SpotifyLibrary
import io.github.nike442.despotifuck.ui.nav.Nav
import io.github.nike442.despotifuck.spotify.CallResult
import io.github.nike442.despotifuck.spotify.Me
import io.github.nike442.despotifuck.ui.home.AccountGate
import io.github.nike442.despotifuck.ui.home.HomeData
import io.github.nike442.despotifuck.ui.home.HomeStore
import io.github.nike442.despotifuck.ui.home.TileRefresh
import io.github.nike442.despotifuck.ui.home.asKeyValue
import io.github.nike442.despotifuck.ui.home.homeShown
import io.github.nike442.despotifuck.ui.nav.Route
import io.github.nike442.despotifuck.ui.settings.PLAYLISTS_PREFS
import io.github.nike442.despotifuck.ui.settings.SettingsScreen
import io.github.nike442.despotifuck.ui.settings.forgetAccount
import io.github.nike442.despotifuck.ui.nav.Tab
import io.github.nike442.despotifuck.ui.nowplaying.NowPlayingActions
import io.github.nike442.despotifuck.ui.nowplaying.NowPlayingScreen
import io.github.nike442.despotifuck.ui.nowplaying.NowPlayingState
import io.github.nike442.despotifuck.ui.playlists.AddToPlaylistSheet
import io.github.nike442.despotifuck.ui.playlists.ListKind
import io.github.nike442.despotifuck.ui.playlists.PlaylistEdit
import io.github.nike442.despotifuck.ui.playlists.SongActions
import io.github.nike442.despotifuck.ui.playlists.PlaylistEdits
import io.github.nike442.despotifuck.ui.playlists.SongRef
import io.github.nike442.despotifuck.ui.playlists.UndoSnackbarHost
import io.github.nike442.despotifuck.ui.theme.DsfColors
import io.github.nike442.despotifuck.ui.theme.GradientHeight
import io.github.nike442.despotifuck.ui.theme.PanelColors
import io.github.nike442.despotifuck.ui.theme.SongWash
import io.github.nike442.despotifuck.ui.theme.LocalPanelLook
import io.github.nike442.despotifuck.ui.settings.Customization
import io.github.nike442.despotifuck.ui.settings.CustomizationScreen
import io.github.nike442.despotifuck.ui.settings.CustomizationStore
import io.github.nike442.despotifuck.ui.settings.CustomColoursScreen
import io.github.nike442.despotifuck.ui.settings.backgroundWash
import io.github.nike442.despotifuck.ui.nav.icon
import io.github.nike442.despotifuck.ui.nav.label
import io.github.nike442.despotifuck.ui.theme.WashState
import io.github.nike442.despotifuck.ui.theme.coverSwatches
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

class ShellActions(
    val onPrev: () -> Unit,
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onWebShown: (GeckoView) -> Unit,
    val onWebHidden: () -> Unit,
    /** Log out of Spotify in the engine; the callback gets whether it worked. */
    val onLogOut: ((Boolean) -> Unit) -> Unit,
    /** The login screen: Back one page inside Spotify's pages, and load the login page again. */
    val onPageBack: () -> Unit,
    val onStartOver: () -> Unit,
)

/** The app: tabs (Home, Search, Library, Settings), the screen on top of the current tab, the mini-player, the login gate. */
@Composable
fun AppShell(
    stats: SpikeStats,
    art: Bitmap?,
    session: GeckoSession?,
    library: SpotifyLibrary?,
    nowPlayingOpen: Boolean,
    onNowPlaying: (Boolean) -> Unit,
    a: ShellActions,
    debug: @Composable () -> Unit,
) {
    val toastContext = LocalContext.current
    // M7: Niko's customization (look, background, tab order, sound rules), saved as he changes it; Log out keeps it
    val customStore = remember { CustomizationStore(toastContext.getSharedPreferences(CustomizationStore.FILE, Context.MODE_PRIVATE).asKeyValue()) }
    var custom by remember { mutableStateOf(customStore.load()) }
    // the app opens on the first tab in Niko's order
    var nav by remember { mutableStateOf(Nav.start(custom.tabs.first())) }
    val changeCustom: ((Customization) -> Customization) -> Unit = { change ->
        custom = change(custom).also(customStore::save)
        // the first tab is where Back from another tab lands
        nav = nav.withFirst(custom.tabs.first())
    }
    var playlistsAttempt by remember { mutableIntStateOf(0) }
    val loggedOut = stats.loggedIn == false
    // kept here, not in the screens, so Back from a playlist returns to the same spot
    val homeGrid = rememberLazyGridState()
    val libraryList = rememberLazyListState()
    // the search words, results and scroll, kept while an artist, album or playlist from them is open
    var search by remember { mutableStateOf(SearchState()) }
    val searchList = rememberLazyListState()
    // kept here so a reopened Now Playing shows the same song's details at once
    var nowPlaying by remember { mutableStateOf(NowPlayingState()) }
    // M6: the colour wash behind the screens (the playing song's cover colours)
    var wash by remember { mutableStateOf(WashState()) }
    val shellScope = rememberCoroutineScope()
    // M3b: playlist changes and their Undo messages, shared by Now Playing, the sheet and the lists. M6: the app's
    // other short messages show the same way (launched here, so a closing screen or sheet doesn't cut them short).
    val snackbar = remember { SnackbarHostState() }
    // the newest message replaces the one showing: each used to wait its 4 s turn, so six failed taps offline meant
    // ~24 s of old messages, with an Undo stuck behind them (stress review 2026-12-15)
    val messages = remember(snackbar) {
        var showing: kotlinx.coroutines.Job? = null
        Messages { text ->
            showing?.cancel()
            showing = shellScope.launch { snackbar.showSnackbar(text) }
        }
    }
    // Now Playing's messages show here, when they happen, even if the screen was closed meanwhile
    LaunchedEffect(nowPlaying.message) {
        val m = nowPlaying.message ?: return@LaunchedEffect
        messages.show(m)
        nowPlaying = nowPlaying.messageShown()
    }
    // M4: the last Home (tiles and playlists) shows at once, then Spotify's fresh answers replace it and are saved
    val homeStore = remember { HomeStore(toastContext.getSharedPreferences(HomeStore.FILE, Context.MODE_PRIVATE).asKeyValue()) }
    var home by remember { mutableStateOf(HomeData.start(homeStore.load())) }
    // Spotify's tiles are asked when Home is shown, at most once a minute (Retry starts a fresh count)
    var tileRefresh by remember { mutableStateOf(TileRefresh()) }
    var tilesAsk by remember { mutableIntStateOf(0) }
    val retryHome = {
        home = home.retrying()
        playlistsAttempt++
        tileRefresh = TileRefresh()
    }
    val lyricsLoader = remember(library) { library?.let { lib -> LyricsLoader({ lib.lyrics(it.uri) }, { LrcLib.fetch(it) }) } }
    // whose answers count: Log out starts a new account (the playlist edits then start again from the cleared
    // "recently used" order) and nothing is asked until the login check has seen the logout
    var gate by remember { mutableStateOf(AccountGate()) }
    val edits = remember(library, gate.account) {
        library?.let { PlaylistEdits(it, shellScope, snackbar, toastContext.getSharedPreferences(PLAYLISTS_PREFS, Context.MODE_PRIVATE)) }
    }
    // Settings: the account (name, picture), loaded each time Settings opens
    var me by remember { mutableStateOf<LoadState<Me>>(LoadState.Loading) }
    LaunchedEffect(nav.top == Route.Settings, library) {
        val lib = library
        if (nav.top != Route.Settings || lib == null) return@LaunchedEffect
        if (me !is LoadState.Loaded) me = LoadState.Loading
        me = me.refreshedWith(retryWhileStarting { lib.me() }.toLoadState())
    }
    val version = remember {
        runCatching { toastContext.packageManager.getPackageInfo(toastContext.packageName, 0).versionName }.getOrNull() ?: "?"
    }
    val logOut = {
        a.onLogOut { ok ->
            if (ok) {
                forgetAccount(homeStore, toastContext.getSharedPreferences(PLAYLISTS_PREFS, Context.MODE_PRIVATE).asKeyValue())
                gate = gate.logOutDone()
                tilesAsk = 0
                nav = Nav.start(custom.tabs.first())
                // the old account's search, song screen and colours go too
                search = SearchState()
                nowPlaying = NowPlayingState()
                wash = WashState()
            } else {
                messages.show("Couldn't log out. Try again.")
            }
        }
    }
    // the song the Add to playlist sheet is open for
    var sheetFor by remember { mutableStateOf<SongRef?>(null) }
    // artist pages kept while Back can reach them (an artist under its album), so Back shows them as they were
    val artistPages = remember { PageMemory<Route.Artist, ArtistMemory>() }
    LaunchedEffect(nav.stack) { artistPages.keepOnly(nav.stack.filterIsInstance<Route.Artist>().toSet()) }
    // what a song row's long-press menu does
    val songs = remember(edits) { edits?.let { SongActions(it, onAddToPlaylist = { s -> sheetFor = s }, onOpen = { r -> nav = nav.push(r) }) } }
    // a song taken out of Liked Songs from its list (or liked again by Undo): Now Playing's ♡ follows
    LaunchedEffect(edits) {
        edits?.applied?.collect { e -> if (e is PlaylistEdit.Liked) nowPlaying = nowPlaying.withLiked(e.song, e.liked) }
    }

    // Log out worked but the logged-out check never came: after AccountGate.WAIT_MS, Home asks again
    LaunchedEffect(gate) {
        if (!gate.loggingOut) return@LaunchedEffect
        delay(AccountGate.WAIT_MS)
        gate = gate.waitOver()
    }

    // Logged out (by Log out, or by Spotify): forget what Home showed, so the next login starts afresh.
    LaunchedEffect(loggedOut) {
        if (!loggedOut) return@LaunchedEffect
        if (gate.loggingOut) gate = gate.loggedOutSeen()
        home = HomeData.start(null)
        me = LoadState.Loading
        tileRefresh = TileRefresh()
    }

    // One list for Home and Library, loaded once (again after logging in, or on Retry).
    LaunchedEffect(library, playlistsAttempt, loggedOut, gate) {
        if (library == null || !gate.mayAsk(loggedOut)) return@LaunchedEffect
        home = when (val r = retryWhileStarting { library.playlists() }) {
            is CallResult.Ok -> home.playlistsLoaded(r.value)
            is CallResult.Failed -> home.playlistsFailed(r.error)
        }
        home.snapshot()?.let(homeStore::save)
    }

    // Home shown (at start, or back from another page): ask for Spotify's tiles if a minute has passed. The asking
    // itself runs in its own effect, so leaving Home doesn't cancel an answer on its way.
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val shown = homeShown(nav.top, nowPlayingOpen, lifecycleState.isAtLeast(Lifecycle.State.RESUMED))
    val mayAsk = gate.mayAsk(loggedOut)
    LaunchedEffect(shown, library, mayAsk, tileRefresh) {
        if (shown && library != null && mayAsk && tileRefresh.shouldAsk(SystemClock.elapsedRealtime())) tilesAsk++
    }
    // keyed on the account too: an answer asked before Log out is dropped
    LaunchedEffect(tilesAsk, gate.account) {
        val lib = library
        if (tilesAsk == 0 || lib == null || !mayAsk) return@LaunchedEffect
        home = when (val r = retryWhileStarting { lib.homeTiles() }) {
            is CallResult.Ok -> home.tilesLoaded(r.value)
            is CallResult.Failed -> home.tilesFailed(r.error)
        }
        home.snapshot()?.let(homeStore::save)
    }

    BackHandler(enabled = nav.back() != null) { nav.back()?.let { nav = it } }
    // declared after the one above, so Back closes Now Playing first
    BackHandler(enabled = nowPlayingOpen && !loggedOut) { onNowPlaying(false) }

    // M6: the wash takes the playing song's cover colours (kept readable); it holds during ads
    LaunchedEffect(art, stats.inAd) {
        val colours = art?.let { runCatching { SongWash.from(coverSwatches(it)) }.getOrNull() }
        wash = wash.coverSeen(colours, stats.inAd)
    }
    // M7: the song's colours, or Niko's own gradient when he switched them off
    val shownWash = backgroundWash(custom, wash)
    val washTop by animateColorAsState(Color(shownWash.top), tween(500), label = "washTop")
    val washMid by animateColorAsState(Color(shownWash.mid), tween(500), label = "washMid")
    // M6: the screens (with the wash) are what the frosted panels blur; the mini-player and tab bar float over them
    val haze = rememberHazeState()
    val density = LocalDensity.current
    var bottomPx by remember { mutableIntStateOf(0) }
    CompositionLocalProvider(
        LocalHaze provides haze,
        LocalMessages provides messages,
        LocalStarting provides (stats.loggedIn == null),
        LocalPanelLook provides custom.look,
    ) {
    Box(Modifier.fillMaxSize().background(DsfColors.Background)) {
        Box(Modifier.fillMaxSize().hazeSource(haze).background(DsfColors.Background)) {
        Box(Modifier.fillMaxWidth().height(GradientHeight).background(Brush.verticalGradient(listOf(washTop, washMid, DsfColors.Background))))
        if (loggedOut) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                LoginScreen(session, stats.canGoBack, a.onWebShown, a.onWebHidden, a.onPageBack, a.onStartOver)
            }
        } else {
            CompositionLocalProvider(LocalBottomInset provides with(density) { bottomPx.toDp() }) {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    when (val top = nav.top) {
                        Route.Home -> HomeScreen(
                            data = home,
                            onRetry = retryHome,
                            onOpen = { nav = nav.push(it) },
                            gridState = homeGrid,
                        )
                        Route.Search -> if (library == null || songs == null) Spinner() else SearchScreen(
                            state = search,
                            onState = { change -> search = change(search) },
                            library = library,
                            listState = searchList,
                            onOpenArtist = { nav = nav.push(Route.Artist(it.uri, it.name)) },
                            onOpenAlbum = { nav = nav.push(Route.Album(it.uri, it.name)) },
                            onOpenPlaylist = { nav = nav.push(Route.Playlist(it.uri, it.name)) },
                            songs = songs,
                            onSeeAllSongs = { nav = nav.push(Route.SearchSongs(it)) },
                        )
                        Route.Library -> LibraryScreen(
                            playlists = home.playlists,
                            onRetry = retryHome,
                            onOpen = { nav = nav.push(Route.Playlist(it.uri, it.name)) },
                            onLiked = { nav = nav.push(Route.Liked) },
                            listState = libraryList,
                        )
                        is Route.Playlist -> if (library == null || songs == null) Spinner() else TrackListScreen(
                            top, top.name, library, ListKind.Playlist, playlistUri = top.uri, songs = songs,
                        ) { offset, limit ->
                            library.playlistTracks(top.uri, offset, limit)
                        }
                        Route.Liked -> if (library == null || songs == null) Spinner() else TrackListScreen(
                            top, "Liked Songs", library, ListKind.Liked, playlistUri = null, songs = songs,
                        ) { offset, limit ->
                            library.likedTracks(offset, limit)
                        }
                        is Route.Artist -> if (library == null || songs == null) Spinner() else ArtistScreen(top, library, songs, artistPages) {
                            nav = nav.push(Route.Album(it.uri, it.name))
                        }
                        is Route.Album -> if (library == null || songs == null) Spinner() else TrackListScreen(
                            top, top.name, library, ListKind.Album, playlistUri = null, songs = songs,
                        ) { offset, limit ->
                            library.albumTracks(top.uri, offset, limit)
                        }
                        is Route.SearchSongs -> if (library == null || songs == null) Spinner() else TrackListScreen(
                            top, top.query, library, ListKind.Search, playlistUri = null, songs = songs,
                        ) { offset, limit ->
                            library.searchTracks(top.query, offset, limit)
                        }
                        Route.Debug -> debug()
                        Route.Customization -> CustomizationScreen(custom, changeCustom, onCustomColours = { nav = nav.push(Route.CustomColours) })
                        Route.CustomColours -> CustomColoursScreen(custom, changeCustom)
                        Route.Settings -> SettingsScreen(
                            me = me,
                            onCustomize = { nav = nav.push(Route.Customization) },
                            onLogOut = logOut,
                            onDebug = { nav = nav.push(Route.Debug) },
                            version = version,
                        )
                    }
                }
            }
        }
        }
        if (!loggedOut) {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { bottomPx = it.height }) {
                if (stats.title.isNotEmpty()) {
                    MiniPlayer(
                        title = stats.title,
                        artist = stats.artist,
                        playing = stats.playing,
                        art = art,
                        onPrev = a.onPrev,
                        onPlayPause = a.onPlayPause,
                        onNext = a.onNext,
                        onOpen = { onNowPlaying(true) },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
                BottomBar(custom.tabs, nav.tab) { nav = nav.select(it) }
            }
        }
        if (library != null && lyricsLoader != null) {
            AnimatedVisibility(
                visible = nowPlayingOpen && !loggedOut,
                enter = slideInVertically { it },
                exit = slideOutVertically { it },
            ) {
                NowPlayingScreen(
                    stats = stats,
                    art = art,
                    state = nowPlaying,
                    onState = { change -> nowPlaying = change(nowPlaying) },
                    library = library,
                    lyrics = lyricsLoader,
                    playlistName = { uri -> (home.playlists as? LoadState.Loaded)?.value?.firstOrNull { it.uri == uri }?.name },
                    scope = shellScope,
                    a = NowPlayingActions(
                        onPrev = a.onPrev,
                        onPlayPause = a.onPlayPause,
                        onNext = a.onNext,
                        onSeek = a.onSeek,
                        onOpenArtist = {
                            onNowPlaying(false)
                            nav = nav.push(Route.Artist(it.uri, it.name))
                        },
                        onOpenAlbum = {
                            onNowPlaying(false)
                            nav = nav.push(Route.Album(it.uri, it.name))
                        },
                        onAddToPlaylist = { sheetFor = it },
                        onClose = { onNowPlaying(false) },
                    ),
                )
            }
        }
        // The Undo message never sits over something that changes the account when it vanishes under a finger: over
        // Now Playing's picture (it ignores taps), or over the tab bar.
        // over Now Playing the screens are hidden under it: the message gets the plain tint, not a blur of them
        if (!loggedOut) CompositionLocalProvider(LocalHaze provides (if (nowPlayingOpen) null else haze)) {
            UndoSnackbarHost(
                snackbar,
                if (nowPlayingOpen) Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 72.dp)
                else Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 4.dp),
            )
        }
        val sheetSong = sheetFor
        if (sheetSong != null && library != null && edits != null && !loggedOut) {
            AddToPlaylistSheet(sheetSong, library, edits, onDismiss = { sheetFor = null })
        }
    }
    }
}

@Composable
private fun BottomBar(tabs: List<Tab>, selected: Tab, onSelect: (Tab) -> Unit) {
    Row(
        Modifier.fillMaxWidth().frosted(RectangleShape, edge = false).navigationBarsPadding().height(64.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // M7: in Niko's order
        tabs.forEach { tab -> TabItem(tab.icon, tab.label, selected == tab) { onSelect(tab) } }
    }
}

@Composable
private fun RowScope.TabItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val color = Color(if (selected) PanelColors.SELECTED else PanelColors.SECONDARY)
    Column(
        Modifier.weight(1f).fillMaxHeight().clickable(onClick = onClick),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = color)
        Text(label, fontSize = 12.sp, color = color)
    }
}
