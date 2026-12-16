package io.github.nike442.despotifuck.engine

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import io.github.nike442.despotifuck.ui.home.asKeyValue
import io.github.nike442.despotifuck.ui.settings.Customization
import io.github.nike442.despotifuck.ui.settings.CustomizationStore
import android.graphics.Bitmap
import android.os.Binder
import android.os.IBinder
import android.os.PowerManager
import io.github.nike442.despotifuck.spotify.CallResult
import io.github.nike442.despotifuck.ui.retryWhileStarting
import io.github.nike442.despotifuck.spotify.SpotifyCalls
import io.github.nike442.despotifuck.spotify.SpotifyLibrary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SpikeStats(
    val title: String = "",
    val artist: String = "",
    val playing: Boolean = false,
    val loggedIn: Boolean? = null,
    /** The page has a page to go back to (the login screen's Back). */
    val canGoBack: Boolean = false,
    val trackChanges: Int = 0,
    val trackChangesScreenOff: Int = 0,
    val adsMuted: Int = 0,
    val requestsBlocked: Int = 0,
    val desktop: Boolean = true,
    val playerRestarts: Int = 0,
    val log: List<String> = emptyList(),
    /** Where the song was at [positionAtMs] (SystemClock.elapsedRealtime), from Gecko; see PositionClock. */
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val positionAtMs: Long = 0,
    val inAd: Boolean = false,
    /** The playing song's exact Spotify id (see SongId), or null when not known for sure. Never logged. */
    val trackUri: String? = null,
)

/** Log out: the song is forgotten (mini-player, Now Playing, the card); the login state, counters and log stay. */
fun SpikeStats.withoutSong(): SpikeStats = copy(
    title = "", artist = "", playing = false, positionMs = 0, durationMs = 0, positionAtMs = 0, inAd = false, trackUri = null,
)

/** Owns the hidden Spotify player (GeckoView) and exposes it to the system through Android's media session. */
class PlaybackService : Service() {

    inner class LocalBinder : Binder() {
        val service: PlaybackService get() = this@PlaybackService
    }

    private val binder = LocalBinder()
    private val _stats = MutableStateFlow(SpikeStats())
    val stats: StateFlow<SpikeStats> = _stats.asStateFlow()

    private val _art = MutableStateFlow<Bitmap?>(null)

    /** Cover of what's playing (from Gecko's media session), for the mini-player. */
    val art: StateFlow<Bitmap?> = _art.asStateFlow()

    lateinit var engine: GeckoEngine
        private set

    /** Spotify API calls through the built-in extension, using the web player's own session. */
    lateinit var calls: SpotifyCalls
        private set

    /** The user's library (playlists, playlist songs, Liked Songs), for the app's screens. */
    lateinit var library: SpotifyLibrary
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var mediaSession: SystemMediaSession
    private lateinit var wakeLock: PowerManager.WakeLock
    private lateinit var powerManager: PowerManager
    private var lastTrack: Pair<String, String>? = null
    private var inAd = false
    private val skips = SkipQueue()
    private var resuming: kotlinx.coroutines.Job? = null
    /** One handler for the timers below, so onDestroy can stop them all (a leftover ticker kept the old service). */
    private val ticks = Handler(Looper.getMainLooper())
    private val skipTick = Runnable {
        skips.tick(android.os.SystemClock.elapsedRealtime())?.let(::dispatch)
        scheduleSkipTick()
    }
    // M6: a page closed while paused in the background is rebuilt only when the app opens or play is pressed
    private val rebuildGate = RebuildGate()
    private val askedSpot = AskedSpot()
    private var appShown = false
    private lateinit var liveChip: LiveChip
    private var lastMedia = MediaState()
    private var lastMediaAt = 0L

    /** When the current page was opened (wall clock, as Android's exit records use). */
    private var pageStartedAt = 0L

    /** When a pause was last asked for (so a pause we asked for isn't mistaken for the music breaking). */
    private var pauseAskedAt = 0L
    private var signalUri: String? = null
    private var signalAt = 0L
    private var songChangeAt = 0L
    private var songKey: Pair<String, String>? = null
    private val chipTicker = object : Runnable {
        override fun run() {
            refreshChip()
            ticks.postDelayed(this, CHIP_TICK_MS)
        }
    }

    /** Position moves on its own between Gecko's updates, so estimate it for the chip's progress ring. */
    private fun refreshChip() {
        val m = lastMedia
        val position = PositionClock.estimate(m.positionMs, m.durationMs, m.playing, android.os.SystemClock.elapsedRealtime() - lastMediaAt)
        val progress = if (m.durationMs > 0) {
            (position * LiveChip.PROGRESS_MAX / m.durationMs).toInt()
        } else {
            null
        }
        liveChip.update(if (inAd) "Ad (muted)" else m.title, m.artist, m.playing, progress)
    }

    // M7: the sound rules (pause at zero volume, and play again when it's turned up within 5 minutes; pause when
    // headphones disconnect). They press pause and play through send(), like any other press.
    private val volumeRule = VolumeRule()
    private lateinit var audio: AudioManager
    private var lastVolume: Pair<Int, String>? = null
    private val volumeObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) = checkVolume()
    }
    private val soundReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                AudioManager.ACTION_AUDIO_BECOMING_NOISY -> onHeadphonesGone()
                VOLUME_CHANGED -> checkVolume()
            }
        }
    }
    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = forgetVolumePause("sound output changed")
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = forgetVolumePause("sound output changed")
    }
    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
            val was = volumeRule.pending
            volumeRule.playersChanged(mediaPlayers(configs))
            if (was && !volumeRule.pending) appendLog("diag: volume pause forgotten (other sound playing)")
        }
    }

    // the log also goes to a file that survives the app being closed (LogFile), written off the main thread
    private val logWriter = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var logFile: LogFile? = null

    override fun onCreate() {
        super.onCreate()
        logFile = LogFile(filesDir)
        appendLog("diag: app started")
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DeSpotiFUCK:playback")
        appendLog("diag: notifications enabled=${androidx.core.app.NotificationManagerCompat.from(this).areNotificationsEnabled()}")
        logProcessExits() // what Android closed since the last look (e.g. before the app was reopened)
        mediaSession = SystemMediaSession(
            service = this,
            onCommand = { cmd, from ->
                appendLog("diag: system command $cmd from $from") // watch, lock screen, Now Bar, notification or Bluetooth
                send(cmd)
            },
            onLog = ::appendLog,
        )
        liveChip = LiveChip(this, ::appendLog)
        appendLog("diag: status-bar chip allowed=${liveChip.canPromote()}")
        ticks.postDelayed(chipTicker, CHIP_TICK_MS)
        engine = GeckoEngine(
            context = this,
            onLog = ::appendLog,
            onMessage = ::onExtensionMessage,
            onMedia = ::onMedia,
            onArtwork = {
                mediaSession.setArtwork(it)
                _art.value = it
            },
            onCanGoBack = { can -> _stats.update { it.copy(canGoBack = can) } },
            onPageLost = { reason ->
                rebuildGate.pageLost(reason, _stats.value.playing, appShown)?.let { engine.rebuildPlayer(it.reason, it.resume) }
                    ?: appendLog("diag: page closed while paused in the background — rebuild put off")
            },
            onSessionReplaced = { resume ->
                if (lastMedia.playing) {
                    // the closed page sends no pause (stress review 2026-12-15): say it stopped, so the ⏸ icon, the
                    // chip and the wake lock don't stay "playing" if the resume fails; a rebuild, not a broken sound part
                    pauseAskedAt = android.os.SystemClock.elapsedRealtime()
                    onMedia(lastMedia.copy(playing = false))
                }
                if (resume) startResume(replace = true) { resumeSong(Resume.plan((library.playerState() as? CallResult.Ok)?.value, askedSpot.take(positionNow()))) }
                pageStartedAt = System.currentTimeMillis()
                logProcessExits()
                signalUri = null
                _stats.update { it.copy(playerRestarts = it.playerRestarts + 1) }
                publishTrackUri()
            },
        )
        pageStartedAt = System.currentTimeMillis()
        calls = SpotifyCalls(send = engine::postToExtension)
        library = SpotifyLibrary(
            calls,
            log = ::appendLog,
            // a play Spotify keeps refusing: its player list never got the page's player (see SpotifyLibrary.playing)
            reloadPlayer = { kotlinx.coroutines.withContext(Dispatchers.Main) { engine.reload() } },
            // a play Spotify took: does the page start the music? (see SpotifyLibrary.playing)
            // an ad counts as started: the page reports "paused" while one plays (a reload then cut the ad short)
            started = { kotlinx.coroutines.withTimeoutOrNull(PLAY_START_WAIT_MS) { _stats.first { it.playing || it.inAd } } != null },
            restartSound = {
                kotlinx.coroutines.withContext(Dispatchers.Main) { closeSoundPart() }
                kotlinx.coroutines.delay(SOUND_RESTART_MS) // Gecko starts a new one when the page plays again
            },
            // a seek, shuffle or repeat Spotify refuses: it forgot the page's player (see SpotifyLibrary.repaired)
            rebuildPlayer = { spot ->
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    if (spot != null) askedSpot.ask(spot)
                    engine.rebuildPlayer("Spotify forgot the player", resume = _stats.value.playing)
                }
            },
        )
        startSoundRules()
        watchInternet()
    }

    /** Tells the engine whenever Android finds the internet working, so a page that failed offline loads again. */
    private val internetCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) engine.internetBack() else engine.internetLost()
        }

        override fun onLost(network: Network) = engine.internetLost()
    }

    private fun watchInternet() {
        runCatching {
            getSystemService(ConnectivityManager::class.java)
                .registerDefaultNetworkCallback(internetCallback, Handler(mainLooper))
        }.onFailure { appendLog("diag: can't watch the internet: ${it.javaClass.simpleName}") }
    }

    private fun startSoundRules() {
        audio = getSystemService(AudioManager::class.java)
        lastVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC) to mediaOutput()
        contentResolver.registerContentObserver(android.provider.Settings.System.CONTENT_URI, true, volumeObserver)
        val filter = IntentFilter().apply {
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            addAction(VOLUME_CHANGED)
        }
        ContextCompat.registerReceiver(this, soundReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        val main = Handler(mainLooper)
        audio.registerAudioDeviceCallback(deviceCallback, main)
        audio.registerAudioPlaybackCallback(playbackCallback, main)
    }

    private fun stopSoundRules() {
        runCatching { contentResolver.unregisterContentObserver(volumeObserver) }
        runCatching { unregisterReceiver(soundReceiver) }
        runCatching { audio.unregisterAudioDeviceCallback(deviceCallback) }
        runCatching { audio.unregisterAudioPlaybackCallback(playbackCallback) }
    }

    private fun customization(): Customization =
        CustomizationStore(getSharedPreferences(CustomizationStore.FILE, Context.MODE_PRIVATE).asKeyValue()).load()

    /** Where media sound goes now (Android 13+; each output keeps its own volume). */
    private fun mediaOutput(): String =
        if (Build.VERSION.SDK_INT >= 33) {
            audio.getAudioDevicesForAttributes(MEDIA_SOUND).firstOrNull()?.let { "${it.type}:${it.address}" } ?: "none"
        } else {
            "default"
        }

    private fun mediaPlayers(configs: List<AudioPlaybackConfiguration>): Int = configs.count {
        it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA || it.audioAttributes.usage == AudioAttributes.USAGE_GAME
    }

    /** The media volume or its output may have changed (Android tells both ways; only a real change counts). */
    private fun checkVolume() {
        val now = audio.getStreamVolume(AudioManager.STREAM_MUSIC) to mediaOutput()
        if (now == lastVolume) return
        lastVolume = now
        val was = volumeRule.pending
        val at = android.os.SystemClock.elapsedRealtime()
        when (volumeRule.volumeChanged(now.first, _stats.value.playing, now.second, at, customization().pauseAtZero)) {
            SoundAction.PAUSE -> {
                appendLog("diag: volume at zero → paused")
                send(PlayerCommand.PAUSE, byRule = true)
                volumeRule.playersChanged(mediaPlayers(audio.activePlaybackConfigurations))
            }
            SoundAction.PLAY -> {
                appendLog("diag: volume up → playing again")
                send(PlayerCommand.PLAY, byRule = true)
            }
            SoundAction.NONE -> if (was && !volumeRule.pending) appendLog("diag: volume pause forgotten (too late, other output or switched off)")
        }
    }

    private fun onHeadphonesGone() {
        forgetVolumePause("headphones gone")
        if (pauseOnNoisy(customization().pauseOnDisconnect, _stats.value.playing)) {
            appendLog("diag: headphones gone → paused")
            send(PlayerCommand.PAUSE, byRule = true)
        }
    }

    private fun forgetVolumePause(why: String) {
        if (!volumeRule.pending) return
        volumeRule.cancel()
        appendLog("diag: volume pause forgotten ($why)")
    }

    /**
     * Log out: pause through the normal command path, then clear Spotify's login from the engine; when that worked,
     * forget the song and take down the media card (notification, Now Bar, watch).
     */
    fun logOut(onDone: (Boolean) -> Unit) {
        send(PlayerCommand.PAUSE)
        engine.logOut { ok ->
            if (ok) {
                _stats.update { it.withoutSong() }
                mediaSession.clear()
                _art.value = null
            }
            onDone(ok)
        }
    }

    /** The app's screen is shown (onStart) or hidden (onStop); opening it runs a put-off rebuild. */
    fun setAppShown(shown: Boolean) {
        appShown = shown
        if (shown) rebuildGate.appShown()?.let { engine.rebuildPlayer(it.reason, it.resume) }
    }

    /**
     * Commands from the app UI and the system media controls (see PlayerCommand), and with [byRule] from the sound
     * rules (M7). Any other press forgets a volume pause, so turning the volume up afterwards won't undo it.
     */
    fun send(command: String, byRule: Boolean = false) {
        if (!byRule) forgetVolumePause("$command pressed")
        // the player reports a press a moment later; until then the sound rules go by what was asked
        when (command) {
            PlayerCommand.PLAY -> volumeRule.asked(true, android.os.SystemClock.elapsedRealtime())
            PlayerCommand.PAUSE -> volumeRule.asked(false, android.os.SystemClock.elapsedRealtime())
        }
        if (command == PlayerCommand.NEXT || command == PlayerCommand.PREV) {
            val now = skips.press(command, android.os.SystemClock.elapsedRealtime())
            scheduleSkipTick()
            if (now == null) return appendLog("diag: skip queued (sent when its turn comes)")
        }
        dispatch(command)
    }

    /**
     * Closes the engine's sound part (the :media process, our own) when it got stuck: Spotify took a play but the page
     * stayed at 0:00 with no sound, whatever it was sent; a fresh one played at once (stress test 2026-12-15).
     */
    private fun closeSoundPart() {
        val am = getSystemService(android.app.ActivityManager::class.java)
        val media = am.runningAppProcesses.orEmpty().firstOrNull { it.processName.endsWith(":media") }
            ?: return appendLog("diag: no sound part to close")
        appendLog("diag: closing the engine's stuck sound part")
        android.os.Process.killProcess(media.pid)
    }

    /** Skips go [SkipQueue.GAP_MS] apart: send the next waiting one when its turn comes. */
    private fun scheduleSkipTick() {
        ticks.removeCallbacks(skipTick)
        skips.waitMs(android.os.SystemClock.elapsedRealtime())?.let { ticks.postDelayed(skipTick, it) }
    }

    /** Sends a command on to the page (or rebuilds / resumes the player first). */
    private fun dispatch(command: String) {
        rebuildGate.command(command)?.let {
            engine.rebuildPlayer(it.reason, it.resume)
            return
        }
        if (command == PlayerCommand.PAUSE) pauseAskedAt = android.os.SystemClock.elapsedRealtime()
        if (command == PlayerCommand.PAUSE && resuming?.isActive == true) {
            resuming?.cancel()
            appendLog("diag: resume stopped (pause pressed)")
        }
        if (command == PlayerCommand.PLAY && !engine.hasMediaSession) {
            // a fresh page (after a rebuild) has nothing to resume: play Spotify's last song again, at the last spot
            val at = askedSpot.take(_stats.value.positionMs)
            startResume(replace = false) { resumeSong(Resume.plan((library.playerState() as? CallResult.Ok)?.value, at)) }
            return
        }
        val wasPlaying = _stats.value.playing
        when (command) {
            PlayerCommand.PLAY -> engine.play()
            PlayerCommand.PAUSE -> engine.pause()
            PlayerCommand.NEXT -> engine.next()
            PlayerCommand.PREV -> engine.previous()
            else -> appendLog("diag: unknown command $command")
        }
        if (command == PlayerCommand.PLAY || (wasPlaying && command != PlayerCommand.PAUSE)) {
            // the music should be playing in a moment; if it isn't and the sound part broke under this page, rebuild
            scope.launch {
                kotlinx.coroutines.delay(PLAY_CHECK_MS)
                if (!_stats.value.playing) recoverSoundPart(logProcessExits(), sinceMs = pageStartedAt)
            }
        }
    }

    fun setDesktop(on: Boolean) {
        _stats.update { it.copy(desktop = on) }
        engine.setDesktop(on)
    }

    private fun onExtensionMessage(msg: PageMessage) {
        when (msg) {
            is PageMessage.Auth -> _stats.update { it.copy(loggedIn = msg.loggedIn) }
            is PageMessage.Blocked -> {
                _stats.update { it.copy(requestsBlocked = it.requestsBlocked + 1) }
                appendLog("blocked ${shortUrl(msg.url)}")
            }
            is PageMessage.Log -> appendLog(msg.msg)
            is PageMessage.State -> Unit // state now comes from Gecko's media session
            is PageMessage.Dump -> {
                DumpWriter.write(this, msg.name, msg.body)
                appendLog("diag: dump saved ${DumpWriter.safeName(msg.name)} (${msg.body.length} chars)")
            }
            is PageMessage.Result -> calls.onResult(msg)
            is PageMessage.Track -> {
                signalUri = msg.uri
                signalAt = android.os.SystemClock.elapsedRealtime()
                publishTrackUri()
            }
        }
    }

    private fun publishTrackUri() {
        val uri = SongId.resolve(signalUri, signalAt, songChangeAt)
        _stats.update { if (it.trackUri == uri) it else it.copy(trackUri = uri) }
    }

    /** Moves the playing song to [positionMs] (Spotify's own seek command); a failure is logged by its code only. */
    fun seek(positionMs: Long) {
        val ms = positionMs.coerceAtLeast(0)
        if (!engine.hasMediaSession) {
            // a fresh page (after a rebuild) has nothing to move yet: the next play starts there (AskedSpot)
            askedSpot.ask(ms)
            _stats.update { it.copy(positionMs = ms, positionAtMs = android.os.SystemClock.elapsedRealtime()) }
            appendLog("diag: seek kept for the next play")
            return
        }
        scope.launch {
            val r = library.seek(ms)
            if (r is CallResult.Failed) appendLog("diag: seek failed ${r.error}")
        }
    }

    private fun onMedia(m: MediaState) {
        val isAd = AdDetector.isAd(m.title, m.artist)
        if (isAd != inAd) {
            inAd = isAd
            engine.muteForAd(isAd)
            if (isAd) engine.traceRequests(AD_TRACE_SECONDS)
            if (isAd) skips.clear() // Spotify takes no skips during an ad
            if (isAd) _stats.update { it.copy(adsMuted = it.adsMuted + 1) }
            appendLog(if (isAd) "audio ad → muted" else "ad over → sound back on")
        }
        mediaSession.update(m)
        if (m.playing != lastMedia.playing && lastMediaAt != 0L) {
            appendLog(if (m.playing) "diag: player playing" else "diag: player paused")
            if (m.playing) {
                forgetVolumePause("playing again")
                askedSpot.forget()
            }
            if (!m.playing) {
                // the music stopped: did Android close part of the engine? Resume unless someone asked to pause.
                val asked = android.os.SystemClock.elapsedRealtime() - pauseAskedAt < PAUSE_ASKED_MS
                val exits = logProcessExits()
                if (!asked) recoverSoundPart(exits, sinceMs = System.currentTimeMillis() - BROKE_WITHIN_MS)
            }
        }
        val now = android.os.SystemClock.elapsedRealtime()
        if (m.title.isNotEmpty() && (m.title to m.artist) != songKey) {
            songKey = m.title to m.artist
            songChangeAt = now
            publishTrackUri()
        }
        if (m.title.isNotEmpty() && !isAd) {
            val track = m.title to m.artist
            if (track != lastTrack) {
                val screenOff = !powerManager.isInteractive
                if (lastTrack != null) {
                    _stats.update {
                        it.copy(
                            trackChanges = it.trackChanges + 1,
                            trackChangesScreenOff = it.trackChangesScreenOff + if (screenOff) 1 else 0,
                        )
                    }
                }
                lastTrack = track
                appendLog("now playing: ${m.title} — ${m.artist}${if (screenOff) " (screen off)" else ""}")
            }
        }
        // the position is only new when Gecko said so (or play/pause changed); other updates keep its time
        val positionAt = if (m.positionMs != lastMedia.positionMs || m.playing != lastMedia.playing || lastMediaAt == 0L) now else lastMediaAt
        _stats.update {
            it.copy(
                title = m.title, artist = m.artist, playing = m.playing,
                positionMs = m.positionMs, durationMs = m.durationMs, positionAtMs = positionAt, inAd = isAd,
            )
        }
        lastMedia = m
        lastMediaAt = positionAt
        refreshChip()
        if (m.playing && !wakeLock.isHeld) wakeLock.acquire(WAKE_LOCK_MAX_MS)
        if (!m.playing && wakeLock.isHeld) wakeLock.release()
    }

    /** Logs the app's processes Android closed since the last look (Android 11+), remembers the look, gives them. */
    private fun logProcessExits(): List<ProcessExits.Exit> {
        if (android.os.Build.VERSION.SDK_INT < 30) return emptyList()
        val prefs = getSharedPreferences(EXITS_PREFS, Context.MODE_PRIVATE)
        val since = prefs.getLong(EXITS_SEEN, System.currentTimeMillis() - EXITS_FIRST_LOOK_MS)
        val exits = try {
            getSystemService(android.app.ActivityManager::class.java)
                .getHistoricalProcessExitReasons(packageName, 0, 0)
                .map { ProcessExits.Exit(it.processName, it.reason, it.timestamp) }
        } catch (e: Exception) {
            appendLog("diag: process exits unreadable ${e.javaClass.simpleName}")
            return emptyList()
        }
        ProcessExits.lines(exits, packageName, since).forEach(::appendLog)
        prefs.edit().putLong(EXITS_SEEN, maxOf(since, exits.maxOfOrNull { it.timeMs } ?: since)).apply()
        return exits
    }

    /**
     * The music failed and the engine's sound part broke down since [sinceMs] under the current page: the page can't
     * play again by itself, so rebuild the player and play the song again at its spot. True if it did.
     */
    private fun recoverSoundPart(exits: List<ProcessExits.Exit>, sinceMs: Long): Boolean {
        if (!::engine.isInitialized || pageStartedAt == 0L) return false
        if (!ProcessExits.soundPartClosed(exits, packageName, maxOf(sinceMs, pageStartedAt))) return false
        pageStartedAt = System.currentTimeMillis() // once per close (onSessionReplaced sets it again)
        val reason = "the sound part was closed by Android"
        val at = positionNow()
        startResume(replace = true) {
            // Spotify still knows the song and its source; the new page can't create a media session to resume by itself
            val before = (library.playerState() as? CallResult.Ok)?.value
            engine.rebuildPlayer(reason, resume = false)
            resumeSong(Resume.plan(before, at))
        }
        return true
    }

    /** Plays the song again on the rebuilt player (once its page has registered), then seeks back to the spot. */
    /**
     * One resume at a time (stress review 2026-12-15: each ▶ pressed while the new page started began another, and the
     * old song could win over one picked meanwhile). [replace]: a newer rebuild's resume takes over; a ▶ press waits.
     */
    private fun startResume(replace: Boolean, block: suspend () -> Unit) {
        if (resuming?.isActive == true) {
            if (!replace) return appendLog("diag: a resume is already on its way")
            resuming?.cancel()
        }
        resuming = scope.launch { block() }
    }

    private suspend fun resumeSong(plan: Resume.Plan?) {
        if (plan == null) return appendLog("diag: nothing to resume")
        val plays = library.playsStarted
        val picked = { library.playsStarted != plays }
        // the new page names its device before Spotify's servers know it: "no-device", then 404 for a few seconds
        val r = retryWhileStarting(alsoWaitFor = setOf("no-device", "http-404")) {
            if (picked()) CallResult.Ok(Unit) else library.play(plan.contextUri, trackUri = plan.trackUri, mayReload = false)
        }
        if (picked()) return appendLog("diag: resume dropped (a song was picked meanwhile)")
        if (r is CallResult.Failed) return appendLog("diag: resume failed ${r.error}")
        appendLog("diag: resumed the song after the rebuild")
        if (plan.positionMs > 0) {
            kotlinx.coroutines.delay(RESUME_SEEK_AFTER_MS)
            if (picked()) return
            val s = library.seek(plan.positionMs, mayRebuild = false)
            if (s is CallResult.Failed) appendLog("diag: seek failed ${s.error}")
        }
    }

    /** Where the song is now: Gecko's last report moved on by the time since, while playing. */
    private fun positionNow(): Long {
        val s = _stats.value
        return PositionClock.estimate(s.positionMs, s.durationMs, s.playing, android.os.SystemClock.elapsedRealtime() - s.positionAtMs)
    }

    fun appendLog(line: String) {
        android.util.Log.i("DSF", line) // also readable over adb: `adb logcat -s DSF`
        val at = System.currentTimeMillis()
        _stats.update { it.copy(log = (it.log + LogTime.stamp(line, at)).takeLast(MAX_LOG)) }
        logFile?.let { f -> runCatching { logWriter.execute { runCatching { f.append(LogTime.fileStamp(line, at)) } } } }
    }

    /** The notification card's own buttons and adb debug commands (via MainActivity) land here. */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_DEBUG) {
            val cmd = DebugCommand.parse(intent.getStringExtra(EXTRA_DEBUG))
            if (cmd == null) appendLog("diag: unknown debug command") else runDebug(cmd)
            return START_STICKY
        }
        SystemMediaState.commandFor(intent?.action)?.let { cmd ->
            appendLog("diag: notification button $cmd")
            send(cmd)
        }
        return START_STICKY
    }

    private fun runDebug(cmd: DebugCommand) {
        when (cmd) {
            is DebugCommand.TraceApi -> {
                val cleared = DumpWriter.clear(this)
                val sent = engine.postToExtension(org.json.JSONObject().put("cmd", "trace-api").put("seconds", cmd.seconds))
                appendLog(
                    if (sent) "diag: API trace started for ${cmd.seconds}s (cleared $cleared old dumps)"
                    else "diag: API trace not started: no extension connection yet, try again in a few seconds"
                )
            }
            DebugCommand.ClearDumps -> appendLog("diag: cleared ${DumpWriter.clear(this)} dumps")
            DebugCommand.SelfTest -> scope.launch { selfTest() }
            DebugCommand.PlayTest -> scope.launch { playTest() }
            is DebugCommand.Probe -> {
                val variables = runCatching { org.json.JSONObject(cmd.variablesJson) }.getOrNull()
                val sent = variables != null && engine.postToExtension(
                    org.json.JSONObject().put("cmd", "probe").put("op", cmd.op).put("variables", variables)
                )
                appendLog(if (sent) "diag: probe ${cmd.op} sent" else "diag: probe ${cmd.op} not sent (bad JSON or no extension)")
            }
            is DebugCommand.ProbePost -> {
                val sent = engine.postToExtension(
                    org.json.JSONObject().put("cmd", "probe-post").put("name", cmd.name).put("address", cmd.address)
                        .put("body", org.json.JSONObject(cmd.bodyJson))
                )
                appendLog(if (sent) "diag: probe-post ${cmd.name} sent" else "diag: probe-post ${cmd.name} not sent (no extension)")
            }
            is DebugCommand.ProbeGet -> {
                val sent = engine.postToExtension(
                    org.json.JSONObject().put("cmd", "probe-get").put("name", cmd.name).put("url", cmd.url)
                )
                appendLog(if (sent) "diag: probe-get ${cmd.name} sent" else "diag: probe-get ${cmd.name} not sent (no extension)")
            }
        }
    }

    /** Read-only checks of the Spotify bridge; logs counts and timings only, never names or titles. */
    private suspend fun selfTest() {
        suspend fun <T> check(fn: String, block: suspend () -> CallResult<T>, describe: (T) -> String): T? {
            val started = android.os.SystemClock.elapsedRealtime()
            val r = block()
            val ms = android.os.SystemClock.elapsedRealtime() - started
            return when (r) {
                is CallResult.Ok -> r.value.also {
                    appendLog(listOf("selftest: $fn ok", describe(it), "${ms}ms").filter(String::isNotEmpty).joinToString(" "))
                }
                is CallResult.Failed -> null.also { appendLog("selftest: $fn failed ${r.error}") }
            }
        }
        check("me", { library.me() }) { "" } ?: return
        val playlists = check("library.playlists", { library.playlists() }) { "items=${it.size}" }
        playlists?.firstOrNull()?.let { first ->
            check("playlist.tracks", { library.playlistTracks(first.uri, offset = 0, limit = 5) }) {
                "items=${it.page.items.size} total=${it.page.total}"
            }
        }
        check("liked.tracks", { library.likedTracks(offset = 0, limit = 5) }) {
            "items=${it.page.items.size} total=${it.page.total}"
        }
        // M2: a fixed, harmless query; the first artist and album it finds
        val found = check("search", { library.search("a", limit = 5) }) {
            "tracks=${it.tracks.size} artists=${it.artists.size} albums=${it.albums.size} playlists=${it.playlists.size}"
        } ?: return
        found.artists.firstOrNull()?.let { a ->
            check("artist.overview", { library.artist(a.uri) }) { "tracks=${it.tracks.size} albums=${it.albums.size}" }
        }
        found.albums.firstOrNull()?.let { a ->
            check("album.tracks", { library.albumTracks(a.uri, offset = 0) }) { "items=${it.page.items.size} total=${it.page.total}" }
        }
    }

    /** Plays the first playlist from its 3rd song; logs the outcome only. */
    private suspend fun playTest() {
        val first = (library.playlists() as? CallResult.Ok)?.value?.firstOrNull()
            ?: return appendLog("playtest: no playlist")
        val page = when (val r = library.playlistTracks(first.uri, offset = 0, limit = 5)) {
            is CallResult.Ok -> r.value
            is CallResult.Failed -> return appendLog("playtest: tracks failed ${r.error}")
        }
        val index = minOf(2, page.page.items.lastIndex)
        val track = page.page.items.getOrNull(index) ?: return appendLog("playtest: empty playlist")
        when (val r = library.play(page.contextUri, track.uri, track.uid, trackIndex = page.page.offset + index)) {
            is CallResult.Ok -> appendLog("playtest: play sent (song ${index + 1})")
            is CallResult.Failed -> appendLog("playtest: play failed ${r.error}")
        }
    }

    override fun onBind(intent: Intent?): IBinder? =
        if (intent?.action == ACTION_LOCAL_BIND) binder else null

    override fun onDestroy() {
        ticks.removeCallbacksAndMessages(null)
        stopSoundRules()
        runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(internetCallback) }
        scope.cancel()
        if (wakeLock.isHeld) wakeLock.release()
        liveChip.clear()
        mediaSession.release()
        engine.close()
        logWriter.shutdown()
        super.onDestroy()
    }

    companion object {
        /** How long a picked song may take to start before the page counts as silent (an ad also counts as started). */
        const val PLAY_START_WAIT_MS = 8_000L
        const val SOUND_RESTART_MS = 1_500L
        const val ACTION_LOCAL_BIND = "io.github.nike442.despotifuck.LOCAL_BIND"
        const val ACTION_DEBUG = "io.github.nike442.despotifuck.DEBUG"
        const val EXTRA_DEBUG = "dsf_debug"
        private const val MAX_LOG = 300
        private const val EXITS_PREFS = "dsf-exits"
        /** Android's own notice that a volume changed (not in the public API, but sent to apps that listen). */
        private const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        private val MEDIA_SOUND = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
        private const val PAUSE_ASKED_MS = 3_000L

        /** A sound-part breakdown this close before the music stopped by itself is why it stopped. */
        private const val BROKE_WITHIN_MS = 5_000L

        /** After ▶ (or ⏭/⏮ while playing), how long the music gets to play before the sound part is suspected. */
        private const val PLAY_CHECK_MS = 4_000L

        /** After a resume, how long the song gets to start before seeking back to the spot. */
        private const val RESUME_SEEK_AFTER_MS = 1_500L
        private const val EXITS_SEEN = "seen-until"
        /** On the very first look, exits from the last 6 hours. */
        private const val EXITS_FIRST_LOOK_MS = 6 * 3_600_000L
        private const val AD_TRACE_SECONDS = 20
        private const val CHIP_TICK_MS = 5_000L
        private const val WAKE_LOCK_MAX_MS = 4L * 60 * 60 * 1000
    }
}
