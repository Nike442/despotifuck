package io.github.nike442.despotifuck.engine

import android.content.Context
import android.graphics.Bitmap
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.MediaSession
import org.mozilla.geckoview.StorageController
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

/** What the page's media session currently reports (Gecko bridges navigator.mediaSession for us). */
data class MediaState(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val playing: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
)

/**
 * The hidden Spotify player, running in GeckoView (Firefox's engine) in desktop mode — the setup that
 * plays the desktop web player on Niko's phone, where Android's WebView would not.
 */
class GeckoEngine(
    private val context: Context,
    private val onLog: (String) -> Unit,
    private val onMessage: (PageMessage) -> Unit,
    private val onMedia: (MediaState) -> Unit,
    private val onArtwork: (Bitmap?) -> Unit,
    /** The page was rebuilt; [resume]: it was playing (the service plays the song again: a fresh page can't). */
    private val onSessionReplaced: (resume: Boolean) -> Unit,
    /** Whether the page has a page to go back to (Spotify's login steps, e.g. its "are you a human" check). */
    private val onCanGoBack: (Boolean) -> Unit = {},
    /** M6: Android closed the page or it crashed; the service decides when to rebuild ([RebuildGate]). */
    private val onPageLost: (reason: String) -> Unit,
) {
    // Android stopped the music service earlier and started it again in the same process: Gecko is still running
    private val runtimeReused = sharedRuntime != null
    private val runtime: GeckoRuntime = runtimeFor(context)

    var session: GeckoSession = newSession()
        private set

    private var mediaSession: MediaSession? = null
    private val media = PageMedia()
    private var currentUrl: String = SpotifyConfig.HOME_URL
    private var desktop = true
    private val pageRetry = PageRetry()

    init {
        if (runtimeReused) onLog("diag: engine started again in the same process")
        installExtension()
        ensureUblockOrigin()
        session.loadUri(SpotifyConfig.HOME_URL)
    }

    // ---- commands -------------------------------------------------------------------------------

    fun play() = withMedia("play") { it.play() }

    /** False until the page plays something: a fresh page (after a rebuild) has no media session to resume. */
    val hasMediaSession: Boolean get() = mediaSession != null
    fun pause() = withMedia("pause") { it.pause() }
    fun next() = withMedia("next") { it.nextTrack() }
    fun previous() = withMedia("previous") { it.previousTrack() }

    /** Silence the page while Spotify plays an audio ad, and ask it to skip (free accounts may ignore that). */
    fun muteForAd(on: Boolean) {
        withMedia(if (on) "mute ad" else "unmute") { ms ->
            ms.muteAudio(on)
            if (on) ms.skipAd()
        }
    }

    fun reload() {
        onLog("diag: reload requested")
        session.loadUri(SpotifyConfig.HOME_URL)
    }

    /** Android says the internet works: load Spotify's page again if its last load failed ([PageRetry]). */
    fun internetBack() {
        if (!pageRetry.internetBack(android.os.SystemClock.elapsedRealtime())) return
        onLog("diag: the internet is back — loading Spotify's page again")
        session.loadUri(SpotifyConfig.HOME_URL)
    }

    /** Android says the internet is gone (see [PageRetry]). */
    fun internetLost() = pageRetry.internetLost()

    /**
     * Log out of Spotify (the service has paused the music): clear spotify.com's cookies and site storage in the engine, then load the
     * player again; the login check then reports logged out and the login screen shows. [onDone] gets whether the
     * clearing worked. Nothing about the account is logged.
     */
    fun logOut(onDone: (Boolean) -> Unit) {
        postToExtension(org.json.JSONObject().put("cmd", "logout"))
        val flags = StorageController.ClearFlags.COOKIES or StorageController.ClearFlags.DOM_STORAGES or
            StorageController.ClearFlags.SITE_DATA
        runtime.storageController.clearDataFromBaseDomain("spotify.com", flags).accept(
            {
                onLog("logout: done")
                // the old page's late callbacks (its pause, its media session going away) carry no song any more
                media.forget()
                mediaSession = null
                session.loadUri(SpotifyConfig.HOME_URL)
                onDone(true)
            },
            { e ->
                onLog("logout: failed ${e?.javaClass?.simpleName}")
                onDone(false)
            },
        )
    }

    /** Back one page inside the web page (the login screen's Back). */
    fun goBack() = session.goBack()

    fun loadTestPage() {
        onLog("diag: loading test page")
        session.loadUri(SpotifyConfig.TEST_URL)
    }

    /** Desktop (default) vs. mobile site. Desktop is the one that lets free accounts pick songs. */
    fun setDesktop(on: Boolean) {
        desktop = on
        session.settings.userAgentMode =
            if (on) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        session.settings.viewportMode =
            if (on) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        onLog("diag: desktop mode ${if (on) "ON" else "OFF"}")
        session.reload()
    }

    /** Keep the page running at full speed even while no view shows it (screen off, app in background). */
    fun keepActive() {
        session.setActive(true)
    }

    fun close() {
        // the extension outlives this engine: its page is gone, and it must connect again to the next one (ExtensionLink)
        postToExtension(org.json.JSONObject().put("cmd", "page-new"))
        link.close()
        session.close()
    }

    private fun withMedia(name: String, action: (MediaSession) -> Unit) {
        val ms = mediaSession
        if (ms == null) onLog("diag: no media session yet, dropped $name") else action(ms)
    }

    // ---- session --------------------------------------------------------------------------------

    private fun newSession(): GeckoSession {
        val settings = GeckoSessionSettings.Builder()
            .usePrivateMode(false)
            .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_DESKTOP)
            .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_DESKTOP)
            .suspendMediaWhenInactive(false)
            .build()
        val s = GeckoSession(settings)
        s.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                currentUrl = url
                onLog("diag: page started ${shortUrl(url)}")
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                onLog("diag: page finished (success=$success)")
                pageRetry.pageFinished(success)
            }
        }
        s.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) = this@GeckoEngine.onCanGoBack(canGoBack)
        }
        s.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onCrash(session: GeckoSession) = onPageLost("page process crashed")
            override fun onKill(session: GeckoSession) = onPageLost("page process killed by Android")
        }
        s.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: ContentPermission,
            ): GeckoResult<Int>? {
                val allow = perm.permission == GeckoSession.PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS ||
                    perm.permission == GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE ||
                    perm.permission == GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE
                onLog("diag: permission ${perm.permission} → ${if (allow) "allow" else "deny"}")
                return GeckoResult.fromValue(if (allow) ContentPermission.VALUE_ALLOW else ContentPermission.VALUE_DENY)
            }
        }
        s.mediaSessionDelegate = object : MediaSession.Delegate {
            override fun onActivated(session: GeckoSession, mediaSession: MediaSession) {
                this@GeckoEngine.mediaSession = mediaSession
                onLog("diag: media session active")
            }

            override fun onDeactivated(session: GeckoSession, mediaSession: MediaSession) {
                this@GeckoEngine.mediaSession = null
                publish { it.copy(playing = false) }
            }

            override fun onMetadata(session: GeckoSession, mediaSession: MediaSession, meta: MediaSession.Metadata) {
                publish { it.copy(title = meta.title.orEmpty(), artist = meta.artist.orEmpty(), album = meta.album.orEmpty()) }
                val art = meta.artwork
                if (art == null) {
                    onArtwork(null)
                } else {
                    art.getBitmap(ARTWORK_PX).accept({ bmp -> onArtwork(bmp) }, { onArtwork(null) })
                }
            }

            override fun onPlay(session: GeckoSession, mediaSession: MediaSession) = publish { it.copy(playing = true) }
            override fun onPause(session: GeckoSession, mediaSession: MediaSession) = publish { it.copy(playing = false) }
            override fun onStop(session: GeckoSession, mediaSession: MediaSession) = publish { it.copy(playing = false) }

            override fun onPositionState(session: GeckoSession, mediaSession: MediaSession, state: MediaSession.PositionState) {
                publish { it.copy(positionMs = (state.position * 1000).toLong(), durationMs = (state.duration * 1000).toLong()) }
            }
        }
        s.open(runtime)
        s.setActive(true)
        // The player is the whole app: ask Gecko to keep this page alive as long as possible,
        // so Android is less likely to kill its process while music plays in the background.
        s.setPriorityHint(GeckoSession.PRIORITY_HIGH)
        return s
    }

    private fun publish(change: (MediaState) -> MediaState) {
        onMedia(media.update(change))
    }

    /** Part of the engine under the page died (the sound part): the page can't play again, so rebuild it. */
    fun rebuildPlayer(reason: String, resume: Boolean) = replaceSession(reason, resume)

    /** Gecko lost the page's process: open a fresh session on the same page and let the UI re-attach. */
    private fun replaceSession(reason: String, resume: Boolean = media.state.playing) {
        onLog("diag: $reason — rebuilding the player")
        val url = currentUrl
        mediaSession = null
        session.close()
        session = newSession()
        if (!desktop) setDesktop(false)
        session.loadUri(url)
        // the old page's player device is gone: the extension waits for the new page to name its own
        postToExtension(org.json.JSONObject().put("cmd", "page-new"))
        // the old page's sound stopped with it; the new page's first report must not carry "playing" over
        media.update { it.copy(playing = false) }
        onSessionReplaced(resume)
    }

    // ---- built-in extension (ad blocking + login check) ------------------------------------------

    private fun installExtension() {
        runtime.webExtensionController
            .ensureBuiltIn(SpotifyConfig.EXTENSION_URI, SpotifyConfig.EXTENSION_ID)
            .accept({ ext ->
                if (ext == null) {
                    onLog("diag: extension missing after install")
                } else {
                    ext.setMessageDelegate(messageDelegate, SpotifyConfig.NATIVE_APP)
                    onLog("diag: extension ready")
                }
            }, { e -> onLog("diag: extension install failed: $e") })
    }

    /**
     * uBlock Origin from addons.mozilla.org, installed once and then kept (and kept updated) by Gecko itself.
     * Its filter lists cover Spotify's web-player ads far better than our seed rules.
     */
    private fun ensureUblockOrigin() {
        val controller = runtime.webExtensionController
        controller.setPromptDelegate(object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(
                extension: WebExtension,
                permissions: Array<String>,
                origins: Array<String>,
                dataCollectionPermissions: Array<String>,
            ): GeckoResult<WebExtension.PermissionPromptResponse>? {
                val ok = extension.id == UBLOCK_ID
                onLog("diag: install prompt for ${extension.id} → ${if (ok) "allow" else "deny"}")
                return GeckoResult.fromValue(WebExtension.PermissionPromptResponse(ok, false, false))
            }
        })
        controller.list().accept({ installed ->
            val ublock = installed?.firstOrNull { it.id == UBLOCK_ID }
            if (ublock != null) {
                onLog("diag: uBlock Origin present (${ublock.metaData.version}, enabled=${ublock.metaData.enabled})")
            } else {
                onLog("diag: installing uBlock Origin…")
                controller.install(UBLOCK_URL).accept(
                    { ext -> onLog("diag: uBlock Origin installed (${ext?.metaData?.version})") },
                    { e -> onLog("diag: uBlock Origin install failed: $e") },
                )
            }
        }, { e -> onLog("diag: could not list extensions: $e") })
    }

    private val portDelegate = object : WebExtension.PortDelegate {
        override fun onPortMessage(message: Any, port: WebExtension.Port) {
            PageMessageParser.parse(message.toString())?.let(onMessage)
                ?: onLog("diag: unreadable extension message ${PageMessageParser.describeUnreadable(message.toString())}")
        }

        override fun onDisconnect(port: WebExtension.Port) {
            link.disconnected(port)
            onLog("diag: extension disconnected (it reconnects by itself)")
        }
    }

    private val link = ExtensionLink<WebExtension.Port> { it.disconnect() }

    /** Sends a message to the built-in extension. False if it isn't connected (it reconnects by itself). */
    fun postToExtension(msg: org.json.JSONObject): Boolean {
        val port = link.port ?: return false
        port.postMessage(msg)
        return true
    }

    /** Ask the extension to log which servers the page contacts for the next [seconds] (used during ads). */
    fun traceRequests(seconds: Int) {
        if (!postToExtension(org.json.JSONObject().put("cmd", "trace").put("seconds", seconds))) {
            onLog("diag: no extension connection, can't trace")
        }
    }

    private val messageDelegate = object : WebExtension.MessageDelegate {
        override fun onConnect(port: WebExtension.Port) {
            if (!link.connected(port)) return // closed: the extension tries again and reaches the next engine
            port.setDelegate(portDelegate)
            onLog("diag: extension connected")
        }
    }

    companion object {
        private const val ARTWORK_PX = 512
        private const val UBLOCK_ID = "uBlock0@raymondhill.net"
        private const val UBLOCK_URL = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi"
        private var sharedRuntime: GeckoRuntime? = null

        /** GeckoView allows exactly one runtime per process. */
        private fun runtimeFor(context: Context): GeckoRuntime =
            sharedRuntime ?: GeckoRuntime.create(
                context.applicationContext,
                GeckoRuntimeSettings.Builder().consoleOutput(true).configFilePath(engineConfig(context)).build(),
            ).also { sharedRuntime = it }

        /** The engine's settings file ([EnginePrefs]), written fresh at each start. */
        private fun engineConfig(context: Context): String {
            val file = java.io.File(context.filesDir, "gecko-config.yaml")
            file.writeText(EnginePrefs.yaml())
            return file.absolutePath
        }
    }
}
