package io.github.nike442.despotifuck.engine

import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.os.PowerManager
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SpikeStats(
    val title: String = "",
    val artist: String = "",
    val playing: Boolean = false,
    val loggedIn: Boolean? = null,
    val trackChanges: Int = 0,
    val trackChangesScreenOff: Int = 0,
    val adsMuted: Int = 0,
    val requestsBlocked: Int = 0,
    val desktop: Boolean = true,
    val playerRestarts: Int = 0,
    val log: List<String> = emptyList(),
)

/** Owns the hidden Spotify player (GeckoView) and exposes it as a Media3 session. */
@UnstableApi
class PlaybackService : MediaSessionService() {

    inner class LocalBinder : Binder() {
        val service: PlaybackService get() = this@PlaybackService
    }

    private val binder = LocalBinder()
    private val _stats = MutableStateFlow(SpikeStats())
    val stats: StateFlow<SpikeStats> = _stats.asStateFlow()

    lateinit var engine: GeckoEngine
        private set

    private lateinit var player: SpikePlayer
    private lateinit var session: MediaSession
    private lateinit var wakeLock: PowerManager.WakeLock
    private lateinit var powerManager: PowerManager
    private var lastTrack: Pair<String, String>? = null
    private var inAd = false
    private val throttle = CommandThrottle(minGapMs = 500)
    private lateinit var liveChip: LiveChip
    private val seenControllers = mutableSetOf<String>()
    private var lastMedia = MediaState()
    private var lastMediaAt = 0L
    private val chipTicker = object : Runnable {
        override fun run() {
            refreshChip()
            android.os.Handler(mainLooper).postDelayed(this, CHIP_TICK_MS)
        }
    }

    /** Position moves on its own between Gecko's updates, so estimate it for the chip's progress ring. */
    private fun refreshChip() {
        val m = lastMedia
        val elapsed = if (m.playing) android.os.SystemClock.elapsedRealtime() - lastMediaAt else 0
        val progress = if (m.durationMs > 0) {
            (((m.positionMs + elapsed).coerceAtMost(m.durationMs)) * LiveChip.PROGRESS_MAX / m.durationMs).toInt()
        } else {
            null
        }
        liveChip.update(if (inAd) "Ad (muted)" else m.title, m.artist, m.playing, progress)
    }
    private var notificationUpdates = 0

    override fun onCreate() {
        super.onCreate()
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DeSpotiFUCK:playback")
        player = SpikePlayer(mainLooper) { cmd ->
            appendLog("diag: system command $cmd") // from the notification, lock screen, Now Bar, watch or Bluetooth
            send(cmd)
        }
        appendLog("diag: notifications enabled=${androidx.core.app.NotificationManagerCompat.from(this).areNotificationsEnabled()}")
        session = MediaSession.Builder(this, player).setCallback(object : MediaSession.Callback {
            override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
                val legacy = controller.controllerVersion == MediaSession.ControllerInfo.LEGACY_CONTROLLER_VERSION
                if (seenControllers.add(controller.packageName)) {
                    appendLog(
                        "diag: controller connected: ${controller.packageName} " +
                            "(version=${controller.controllerVersion}, legacy=$legacy, trusted=${controller.isTrusted})"
                    )
                }
                // Experiment (v0.1.7): the Galaxy Watch reads our song over Media3 but its presses never arrive.
                // Refuse its Media3 connection so it falls back to the standard Android media session, like the lock screen.
                if (controller.packageName == WATCH_PLUGIN && !legacy) {
                    appendLog("diag: refusing Media3 link for the watch so it uses the standard media session")
                    return MediaSession.ConnectionResult.reject()
                }
                return super.onConnect(session, controller)
            }

            @Deprecated("diagnostics only")
            override fun onPlayerCommandRequest(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                playerCommand: Int,
            ): Int {
                if (controller.packageName != packageName) {
                    appendLog("diag: ${controller.packageName} requested player command $playerCommand")
                }
                @Suppress("DEPRECATION")
                return super.onPlayerCommandRequest(session, controller, playerCommand)
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: androidx.media3.session.SessionCommand,
                args: android.os.Bundle,
            ): com.google.common.util.concurrent.ListenableFuture<androidx.media3.session.SessionResult> {
                appendLog("diag: custom command '${customCommand.customAction}' from ${controller.packageName}")
                return super.onCustomCommand(session, controller, customCommand, args)
            }

            override fun onMediaButtonEvent(
                session: MediaSession,
                controllerInfo: MediaSession.ControllerInfo,
                intent: Intent,
            ): Boolean {
                @Suppress("DEPRECATION")
                val key = intent.getParcelableExtra<android.view.KeyEvent>(Intent.EXTRA_KEY_EVENT)
                appendLog("diag: media button ${key?.keyCode} action=${key?.action} from ${controllerInfo.packageName}")
                return super.onMediaButtonEvent(session, controllerInfo, intent)
            }
        }).build()
        liveChip = LiveChip(this, ::appendLog)
        appendLog("diag: status-bar chip allowed=${liveChip.canPromote()}")
        android.os.Handler(mainLooper).postDelayed(chipTicker, CHIP_TICK_MS)
        addSession(session)
        engine = GeckoEngine(
            context = this,
            onLog = ::appendLog,
            onMessage = ::onExtensionMessage,
            onMedia = ::onMedia,
            onArtwork = { player.onArtwork(it) },
            onSessionReplaced = { _stats.update { it.copy(playerRestarts = it.playerRestarts + 1) } },
        )
    }

    /** Commands from the app UI and the system media controls (JSON strings, see SpikePlayer.CMD_*). */
    fun send(command: String) {
        if (!throttle.allow(command)) {
            appendLog("diag: skip ignored (too fast)")
            return
        }
        when (command) {
            SpikePlayer.CMD_PLAY -> engine.play()
            SpikePlayer.CMD_PAUSE -> engine.pause()
            SpikePlayer.CMD_NEXT -> engine.next()
            SpikePlayer.CMD_PREV -> engine.previous()
            else -> appendLog("diag: unknown command $command")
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
        }
    }

    private fun onMedia(m: MediaState) {
        val isAd = AdDetector.isAd(m.title, m.artist)
        if (isAd != inAd) {
            inAd = isAd
            engine.muteForAd(isAd)
            if (isAd) engine.traceRequests(AD_TRACE_SECONDS)
            if (isAd) _stats.update { it.copy(adsMuted = it.adsMuted + 1) }
            appendLog(if (isAd) "audio ad → muted" else "ad over → sound back on")
        }
        player.onPageState(PageMessage.State(m.title, m.artist, m.album, null, m.playing, m.positionMs, m.durationMs, isAd))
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
        _stats.update { it.copy(title = m.title, artist = m.artist, playing = m.playing) }
        lastMedia = m
        lastMediaAt = android.os.SystemClock.elapsedRealtime()
        refreshChip()
        if (m.playing && !wakeLock.isHeld) wakeLock.acquire(WAKE_LOCK_MAX_MS)
        if (!m.playing && wakeLock.isHeld) wakeLock.release()
    }

    fun appendLog(line: String) {
        _stats.update { it.copy(log = (it.log + line).takeLast(MAX_LOG)) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession {
        appendLog("diag: media controller connected: ${controllerInfo.packageName}")
        return session
    }

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        if (notificationUpdates < 5) {
            notificationUpdates++
            appendLog(
                "diag: notification update (foreground=$startInForegroundRequired, playing=${session.player.isPlaying}, " +
                    "state=${session.player.playbackState})"
            )
        }
        super.onUpdateNotification(session, startInForegroundRequired)
    }

    override fun onBind(intent: Intent?): IBinder? =
        if (intent?.action == ACTION_LOCAL_BIND) binder else super.onBind(intent)

    override fun onDestroy() {
        if (wakeLock.isHeld) wakeLock.release()
        liveChip.clear()
        session.release()
        player.release()
        engine.close()
        super.onDestroy()
    }

    companion object {
        const val ACTION_LOCAL_BIND = "io.github.nike442.despotifuck.LOCAL_BIND"
        private const val MAX_LOG = 300
        private const val AD_TRACE_SECONDS = 20
        private const val CHIP_TICK_MS = 5_000L
        private const val WATCH_PLUGIN = "com.samsung.wearable.watch7plugin"
        private const val WAKE_LOCK_MAX_MS = 4L * 60 * 60 * 1000
    }
}
