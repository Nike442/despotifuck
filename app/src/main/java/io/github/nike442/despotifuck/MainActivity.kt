package io.github.nike442.despotifuck

import android.Manifest
import androidx.lifecycle.Lifecycle
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.nike442.despotifuck.engine.PlaybackService
import io.github.nike442.despotifuck.engine.PlayerCommand
import io.github.nike442.despotifuck.engine.SpikeStats
import io.github.nike442.despotifuck.ui.AppShell
import io.github.nike442.despotifuck.ui.ShellActions
import io.github.nike442.despotifuck.ui.SpikeActions
import io.github.nike442.despotifuck.ui.SpikeScreen
import io.github.nike442.despotifuck.ui.theme.DsfTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private var service by mutableStateOf<PlaybackService?>(null)
    private var showWeb by mutableStateOf(false)
    private var fullWeb by mutableStateOf(false)
    private var nowPlayingOpen by mutableStateOf(false)
    private val noStats = MutableStateFlow(SpikeStats())
    private val noArt = MutableStateFlow<android.graphics.Bitmap?>(null)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = (binder as PlaybackService.LocalBinder).service
            service?.setAppShown(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        val intent = Intent(this, PlaybackService::class.java)
        startService(intent)
        bindService(Intent(intent).setAction(PlaybackService.ACTION_LOCAL_BIND), connection, BIND_AUTO_CREATE)
        forwardDebug(getIntent())
        // not on a re-creation, nor when Android relaunches the app from Recents with the old notification tap
        if (savedInstanceState == null && getIntent().flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) {
            openFrom(getIntent())
        }

        setContent {
            DsfTheme {
                val svc = service
                val stats by (svc?.stats ?: noStats).collectAsState()
                val art by (svc?.art ?: noArt).collectAsState()
                // re-read on every recomposition: the engine swaps sessions after a page-process crash
                val session = svc?.engine?.session
                val onWebShown: (org.mozilla.geckoview.GeckoView) -> Unit = { view ->
                    view.postDelayed({ svc?.appendLog("diag: web player shown ${view.width}x${view.height}") }, 300)
                }
                val onWebHidden: () -> Unit = { svc?.engine?.keepActive() }
                val onPlayPause = { svc?.send(if (stats.playing) PlayerCommand.PAUSE else PlayerCommand.PLAY); Unit }
                AppShell(
                    stats = stats,
                    art = art,
                    session = session,
                    library = svc?.library,
                    nowPlayingOpen = nowPlayingOpen,
                    onNowPlaying = { nowPlayingOpen = it },
                    a = ShellActions(
                        onPrev = { svc?.send(PlayerCommand.PREV) },
                        onPlayPause = onPlayPause,
                        onNext = { svc?.send(PlayerCommand.NEXT) },
                        onSeek = { svc?.seek(it) },
                        onWebShown = onWebShown,
                        onWebHidden = onWebHidden,
                        onLogOut = { done -> svc?.engine?.logOut(done) ?: done(false) },
                        onPageBack = { svc?.engine?.goBack() },
                        onStartOver = { svc?.engine?.reload() },
                    ),
                    debug = {
                        SpikeScreen(
                            stats = stats,
                            showWeb = showWeb,
                            fullWeb = fullWeb,
                            session = session,
                            a = SpikeActions(
                                onToggleWeb = { showWeb = !showWeb },
                                onToggleFullWeb = {
                                    fullWeb = !fullWeb
                                    svc?.appendLog("diag: full screen ${if (fullWeb) "ON" else "OFF"}")
                                },
                                onPrev = { svc?.send(PlayerCommand.PREV) },
                                onPlayPause = onPlayPause,
                                onNext = { svc?.send(PlayerCommand.NEXT) },
                                onBattery = ::requestUnrestrictedBattery,
                                onReload = { svc?.engine?.reload() },
                                onTestPage = { svc?.engine?.loadTestPage() },
                                onCopyLog = { copyLog(stats) },
                                onToggleDesktop = { svc?.setDesktop(!stats.desktop) },
                                onWebShown = onWebShown,
                                onWebHidden = onWebHidden,
                            ),
                        )
                    },
                )
            }
        }
    }

    private fun copyLog(stats: SpikeStats) {
        val text = buildString {
            appendLine(
                "DeSpotiFUCK ${packageManager.getPackageInfo(packageName, 0).versionName} on " +
                    "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}"
            )
            appendLine(
                "engine=gecko loggedIn=${stats.loggedIn} playing=${stats.playing} adsMuted=${stats.adsMuted} blocked=${stats.requestsBlocked} " +
                    "desktop=${stats.desktop} restarts=${stats.playerRestarts}"
            )
            stats.log.forEach { appendLine(it) }
        }
        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(ClipData.newPlainText("DeSpotiFUCK log", text))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        forwardDebug(intent)
        openFrom(intent)
    }

    /** The notification, the Now Bar and the status-bar chip open Now Playing (OpenRequest). */
    private fun openFrom(intent: Intent?) {
        if (OpenRequest.wantsNowPlaying(intent?.getStringExtra(OpenRequest.EXTRA))) nowPlayingOpen = true
    }

    /** `adb shell am start -n …/.MainActivity --es dsf_debug <command>` → the service (see DebugCommand). */
    private fun forwardDebug(intent: Intent?) {
        val cmd = intent?.getStringExtra(PlaybackService.EXTRA_DEBUG) ?: return
        startService(
            Intent(this, PlaybackService::class.java)
                .setAction(PlaybackService.ACTION_DEBUG)
                .putExtra(PlaybackService.EXTRA_DEBUG, cmd)
        )
    }

    private fun requestUnrestrictedBattery() {
        startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
    }

    override fun onStart() {
        super.onStart()
        service?.setAppShown(true)
    }

    override fun onStop() {
        service?.setAppShown(false)
        super.onStop()
    }

    override fun onDestroy() {
        unbindService(connection)
        super.onDestroy()
    }
}
