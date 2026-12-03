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
    val desktopUa: Boolean = false,
    val rendererRestarts: Int = 0,
    val softwareRender: Boolean = false,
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
    private lateinit var adFilter: AdFilter

    private fun buildWebView(): WebView {
        val wv = SpotifyWebViewFactory.create(
            context = webContext,
            filter = adFilter,
            onMessage = ::onPageMessage,
            onBlocked = { url ->
                _stats.update { it.copy(requestsBlocked = it.requestsBlocked + 1) }
                appendLog("blocked ${shortUrl(url)}")
            },
            onReply = { replyProxy = it },
            onLog = { line ->
                appendLog(line)
                if (line.startsWith("diag: page finished")) refreshLogin()
            },
            onRendererGone = { android.os.Handler(mainLooper).post(::rebuildWebView) },
        )
        // Give the detached WebView a phone-sized layout so the page renders while hidden.
        wv.layout(0, 0, 1080, 2000)
        if (_stats.value.desktopUa) DesktopDisguise.apply(wv.settings, true, ::appendLog)
        return wv
    }

    /** Android killed the page's renderer: the old WebView is unusable, so replace it and reload. */
    private fun rebuildWebView() {
        val old = webView
        val url = old.url ?: SpotifyConfig.HOME_URL
        (old.parent as? android.view.ViewGroup)?.removeView(old)
        old.destroy()
        replyProxy = null
        webView = buildWebView()
        _stats.update { it.copy(rendererRestarts = it.rendererRestarts + 1) }
        appendLog("diag: web player rebuilt, reloading ${shortUrl(url)}")
        webView.loadUrl(url)
    }

    /** Login state comes from Spotify's session cookie, not from guessing at page buttons. */
    private fun refreshLogin() {
        val cookies = android.webkit.CookieManager.getInstance()
        val loggedIn = SessionCookies.isLoggedIn(cookies.getCookie(SpotifyConfig.HOME_URL))
        if (loggedIn && _stats.value.loggedIn != true) cookies.flush()
        _stats.update { it.copy(loggedIn = loggedIn) }
    }

    override fun onCreate() {
        super.onCreate()
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "DeSpotiFUCK:playback")
        webContext = MutableContextWrapper(applicationContext)
        adFilter = AdFilter.fromAsset(this)
        webView = buildWebView()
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
            is PageMessage.Auth -> refreshLogin()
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

    /** Experiment only: the old desktop disguise. Off by default (mobile web player works, desktop doesn't). */
    fun setDesktopUa(on: Boolean) {
        DesktopDisguise.apply(webView.settings, on, ::appendLog)
        _stats.update { it.copy(desktopUa = on) }
        appendLog("diag: desktop user-agent ${if (on) "ON" else "OFF"}: ${webView.settings.userAgentString.take(120)}")
        webView.reload()
    }

    /** Experiment: draw the WebView with the CPU instead of the GPU, to test for a graphics/compositing bug. */
    fun setSoftwareRender(on: Boolean) {
        webView.setLayerType(if (on) android.view.View.LAYER_TYPE_SOFTWARE else android.view.View.LAYER_TYPE_NONE, null)
        _stats.update { it.copy(softwareRender = on) }
        appendLog("diag: software rendering ${if (on) "ON" else "OFF"}")
        webView.invalidate()
    }

    /** Experiment: undo common "hide the page until X" tricks on the current page. */
    fun forceShow() {
        webView.evaluateJavascript(FORCE_SHOW_JS) { result -> appendLog("diag: force show $result") }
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
        private val FORCE_SHOW_JS = """
            (function () {
              try {
                var st = document.createElement('style');
                st.textContent = 'html,body{opacity:1!important;visibility:visible!important;filter:none!important;' +
                  'pointer-events:auto!important;height:auto!important;min-height:100vh!important;' +
                  'max-height:none!important;overflow:visible!important}';
                document.head.appendChild(st);
                var n = 0;
                document.querySelectorAll('[inert]').forEach(function (e) { e.removeAttribute('inert'); n++; });
                return 'ok, removed inert from ' + n;
              } catch (e) { return 'failed: ' + e; }
            })()
        """.trimIndent()

        private val INSPECT_JS = """
            (function () {
              function describe(e) {
                if (!e) return null;
                var cs = getComputedStyle(e), r = e.getBoundingClientRect();
                return 'class=' + String(e.className).slice(0, 120) + ' op=' + cs.opacity + ' vis=' + cs.visibility +
                  ' pe=' + cs.pointerEvents + ' filter=' + cs.filter + ' display=' + cs.display +
                  ' h=' + cs.height + ' minH=' + cs.minHeight + ' ovf=' + cs.overflowX + '/' + cs.overflowY +
                  ' inert=' + e.hasAttribute('inert') + ' rect=' + [Math.round(r.left), Math.round(r.top), Math.round(r.width), Math.round(r.height)] +
                  ' style=' + (e.getAttribute('style') || '').slice(0, 120);
              }
              function unitProbe() {
                var out = {};
                ['vh', 'svh', 'lvh', 'dvh'].forEach(function (u) {
                  var d = document.createElement('div');
                  d.style.cssText = 'position:absolute;top:0;left:0;width:1px;visibility:hidden;height:100' + u;
                  document.documentElement.appendChild(d);
                  out[u] = Math.round(d.getBoundingClientRect().height);
                  d.remove();
                });
                return out;
              }
              function clipChain(t) {
                var out = [];
                for (var e = t; e; e = e.parentElement) {
                  var cs = getComputedStyle(e), r = e.getBoundingClientRect();
                  if (cs.overflowX !== 'visible' || cs.overflowY !== 'visible') {
                    out.push(e.tagName + '.' + String(e.className).slice(0, 20) + ' ovf=' + cs.overflowX + '/' + cs.overflowY +
                      ' h=' + Math.round(r.height));
                  }
                }
                return out;
              }
              function chainPointer(t) {
                var out = [];
                for (var e = t; e; e = e.parentElement) {
                  var cs = getComputedStyle(e);
                  if (cs.pointerEvents === 'none' || e.hasAttribute('inert')) out.push(e.tagName + '.' + String(e.className).slice(0, 20));
                }
                return out;
              }
              try {
                var w = window;
                if (!w.__dsfRaf) {
                  w.__dsfRaf = { n: 0, t: Date.now() };
                  (function f() { w.__dsfRaf.n++; requestAnimationFrame(f); })();
                }
                var b = document.body;
                var vis = 0;
                if (b) b.querySelectorAll('input,button,a,form').forEach(function (e) {
                  var r = e.getBoundingClientRect(); if (r.width > 0 && r.height > 0) vis++;
                });
                var target = document.querySelector('h1') || document.querySelector('input');
                var chain = [];
                for (var e = target; e && e !== document.documentElement; e = e.parentElement) {
                  var cs = getComputedStyle(e);
                  if (parseFloat(cs.opacity) < 1 || cs.visibility !== 'visible' || cs.display === 'none' ||
                      cs.transform !== 'none' || cs.animationName !== 'none' || cs.clipPath !== 'none' ||
                      cs.filter !== 'none' || (cs.maskImage && cs.maskImage !== 'none') ||
                      (cs.contentVisibility && cs.contentVisibility !== 'visible') || cs.mixBlendMode !== 'normal') {
                    chain.push(e.tagName + '.' + String(e.className).slice(0, 20) + ' op=' + cs.opacity +
                      ' vis=' + cs.visibility + ' tf=' + cs.transform.slice(0, 30) + ' anim=' + cs.animationName +
                      ' ' + cs.animationPlayState);
                  }
                }
                var tr = target ? target.getBoundingClientRect() : null;
                var mid = document.elementFromPoint(innerWidth / 2, innerHeight / 2);
                var atTarget = tr ? document.elementFromPoint(tr.left + tr.width / 2, tr.top + tr.height / 2) : null;
                var btn = document.querySelector('button[type=submit], button');
                var tcs = target ? getComputedStyle(target) : null;
                var bcs = btn ? getComputedStyle(btn) : null;
                return JSON.stringify({
                  url: location.host + location.pathname,
                  uaData: navigator.userAgentData ? navigator.userAgentData.platform + ' mobile=' + navigator.userAgentData.mobile : 'none',
                  ready: document.readyState,
                  visibility: document.visibilityState,
                  focus: document.hasFocus(),
                  rafFrames: w.__dsfRaf.n, rafMs: Date.now() - w.__dsfRaf.t,
                  fonts: document.fonts ? document.fonts.status : null,
                  vw: innerWidth, vh: innerHeight, dpr: devicePixelRatio,
                  scrollY: scrollY, docH: document.documentElement.scrollHeight,
                  bodyChildren: b ? b.children.length : -1,
                  elements: document.getElementsByTagName('*').length,
                  inputs: document.getElementsByTagName('input').length,
                  visibleControls: vis,
                  target: target ? target.tagName + ' ' + (target.innerText || target.placeholder || '').slice(0, 30) : null,
                  targetRect: tr ? [Math.round(tr.left), Math.round(tr.top), Math.round(tr.width), Math.round(tr.height)] : null,
                  hiddenBy: chain,
                  atCenter: mid ? mid.tagName + '.' + String(mid.className).slice(0, 30) : null,
                  atTarget: atTarget ? atTarget.tagName + '.' + String(atTarget.className).slice(0, 30) : null,
                  targetColor: tcs ? tcs.color : null,
                  bodyBg: getComputedStyle(document.body).backgroundColor,
                  htmlBg: getComputedStyle(document.documentElement).backgroundColor,
                  button: btn ? (btn.innerText || '').slice(0, 20) + ' bg=' + bcs.backgroundColor + ' color=' + bcs.color : null,
                  animations: document.getAnimations ? document.getAnimations().length : null,
                  units: unitProbe(),
                  root: describe(document.documentElement),
                  body: describe(document.body),
                  inertCount: document.querySelectorAll('[inert]').length,
                  ariaHiddenCount: document.querySelectorAll('[aria-hidden=true]').length,
                  targetPointer: chainPointer(target),
                  clippedBy: clipChain(target),
                  text: b ? b.innerText.replace(/\s+/g, ' ').slice(0, 120) : null
                });
              } catch (e) { return 'inspect failed: ' + e; }
            })()
        """.trimIndent()
        private const val WAKE_LOCK_MAX_MS = 4L * 60 * 60 * 1000
    }
}
