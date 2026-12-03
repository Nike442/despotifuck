package io.github.nike442.despotifuck.engine

import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.os.Binder
import android.os.IBinder
import android.os.PowerManager
import android.webkit.WebView
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.webkit.JavaScriptReplyProxy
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
    val adsSeen: Int = 0,
    val requestsBlocked: Int = 0,
    val mobileUa: Boolean = false,
    val log: List<String> = emptyList(),
)

/** Owns the single hidden Spotify WebView and exposes it as a Media3 session. */
@UnstableApi
class PlaybackService : MediaSessionService() {

    inner class LocalBinder : Binder() {
        val service: PlaybackService get() = this@PlaybackService
    }

    private val binder = LocalBinder()
    private val _stats = MutableStateFlow(SpikeStats())
    val stats: StateFlow<SpikeStats> = _stats.asStateFlow()

    lateinit var webView: WebView
        private set
    lateinit var webContext: MutableContextWrapper
        private set

    private lateinit var player: SpikePlayer
    private lateinit var session: MediaSession
    private lateinit var wakeLock: PowerManager.WakeLock
    private lateinit var powerManager: PowerManager
    private var replyProxy: JavaScriptReplyProxy? = null
    private var lastTrack: Pair<String, String>? = null
    private var inAd = false

    override fun onCreate() {
        super.onCreate()
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DeSpotiFUCK:playback")
        webContext = MutableContextWrapper(applicationContext)
        webView = SpotifyWebViewFactory.create(
            context = webContext,
            filter = AdFilter.fromAsset(this),
            onMessage = ::onPageMessage,
            onBlocked = { url ->
                _stats.update { it.copy(requestsBlocked = it.requestsBlocked + 1) }
                appendLog("blocked $url")
            },
            onReply = { replyProxy = it },
            onLog = ::appendLog,
        )
        // Give the detached WebView a desktop-sized layout so the page renders while hidden.
        webView.layout(0, 0, 1280, 800)
        webView.loadUrl(SpotifyConfig.HOME_URL)

        player = SpikePlayer(mainLooper, ::send)
        session = MediaSession.Builder(this, player).build()
        addSession(session)
    }

    fun send(command: String) {
        val proxy = replyProxy
        if (proxy == null) {
            appendLog("no page connection yet, dropped $command")
        } else {
            proxy.postMessage(command)
        }
    }

    private fun onPageMessage(msg: PageMessage) {
        when (msg) {
            is PageMessage.State -> onState(msg)
            is PageMessage.Auth -> _stats.update { it.copy(loggedIn = msg.loggedIn) }
            is PageMessage.Log -> appendLog("page: ${msg.msg}")
        }
    }

    private fun onState(s: PageMessage.State) {
        player.onPageState(s)
        if (s.isAd && !inAd) {
            _stats.update { it.copy(adsSeen = it.adsSeen + 1) }
            appendLog("ad detected, skipping")
            send(SpikePlayer.CMD_NEXT)
        }
        inAd = s.isAd
        if (!s.isAd && s.title.isNotEmpty()) {
            val track = s.title to s.artist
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
                appendLog("now playing: ${s.title} — ${s.artist}${if (screenOff) " (screen off)" else ""}")
            }
        }
        _stats.update { it.copy(title = s.title, artist = s.artist, playing = s.playing) }
        if (s.playing && !wakeLock.isHeld) wakeLock.acquire(WAKE_LOCK_MAX_MS)
        if (!s.playing && wakeLock.isHeld) wakeLock.release()
    }

    fun reload() {
        appendLog("diag: reload requested")
        webView.loadUrl(SpotifyConfig.HOME_URL)
    }

    /** Loads a plain non-Spotify page to tell "WebView can't draw" apart from "Spotify won't load". */
    fun loadTestPage() {
        appendLog("diag: loading test page")
        webView.loadUrl(TEST_URL)
    }

    /** Summarises what is actually inside the current page. */
    fun inspectPage() {
        webView.evaluateJavascript(INSPECT_JS) { result -> appendLog("diag: inspect $result") }
    }

    /** Experiment: use the WebView's own (mobile) user-agent instead of the desktop one, then reload. */
    fun setMobileUa(on: Boolean) {
        webView.settings.userAgentString = if (on) null else SpotifyConfig.DESKTOP_UA
        _stats.update { it.copy(mobileUa = on) }
        appendLog("diag: mobile user-agent ${if (on) "ON" else "OFF"}: ${webView.settings.userAgentString.take(120)}")
        webView.reload()
    }

    fun appendLog(line: String) {
        _stats.update { it.copy(log = (it.log + line).takeLast(MAX_LOG)) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession = session

    override fun onBind(intent: Intent?): IBinder? =
        if (intent?.action == ACTION_LOCAL_BIND) binder else super.onBind(intent)

    override fun onDestroy() {
        if (wakeLock.isHeld) wakeLock.release()
        session.release()
        player.release()
        webView.destroy()
        super.onDestroy()
    }

    companion object {
        const val ACTION_LOCAL_BIND = "io.github.nike442.despotifuck.LOCAL_BIND"
        private const val MAX_LOG = 200
        const val TEST_URL = "https://example.com/"
        private val INSPECT_JS = """
            (function () {
              try {
                var b = document.body;
                var vis = 0;
                if (b) b.querySelectorAll('input,button,a,form').forEach(function (e) {
                  var r = e.getBoundingClientRect(); if (r.width > 0 && r.height > 0) vis++;
                });
                return JSON.stringify({
                  url: location.host + location.pathname,
                  ready: document.readyState,
                  vw: innerWidth, vh: innerHeight, dpr: devicePixelRatio,
                  bodyChildren: b ? b.children.length : -1,
                  elements: document.getElementsByTagName('*').length,
                  scripts: document.scripts.length,
                  iframes: document.getElementsByTagName('iframe').length,
                  inputs: document.getElementsByTagName('input').length,
                  visibleControls: vis,
                  text: b ? b.innerText.replace(/\s+/g, ' ').slice(0, 200) : null,
                  rootHtml: b ? b.innerHTML.slice(0, 300) : null
                });
              } catch (e) { return 'inspect failed: ' + e; }
            })()
        """.trimIndent()
        private const val WAKE_LOCK_MAX_MS = 4L * 60 * 60 * 1000
    }
}
