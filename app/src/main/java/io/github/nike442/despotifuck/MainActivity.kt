package io.github.nike442.despotifuck

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import io.github.nike442.despotifuck.engine.PlaybackService
import io.github.nike442.despotifuck.engine.SpikePlayer
import io.github.nike442.despotifuck.engine.SpikeStats
import io.github.nike442.despotifuck.ui.SpikeScreen
import kotlinx.coroutines.flow.MutableStateFlow

@UnstableApi
class MainActivity : ComponentActivity() {

    private var service by mutableStateOf<PlaybackService?>(null)
    private var showWeb by mutableStateOf(false)
    private val noStats = MutableStateFlow(SpikeStats())

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = (binder as PlaybackService.LocalBinder).service
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        val intent = Intent(this, PlaybackService::class.java)
        startService(intent)
        bindService(Intent(intent).setAction(PlaybackService.ACTION_LOCAL_BIND), connection, BIND_AUTO_CREATE)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface {
                    val svc = service
                    val stats by (svc?.stats ?: noStats).collectAsState()
                    SpikeScreen(
                        stats = stats,
                        showWeb = showWeb,
                        webView = svc?.webView,
                        onToggleWeb = { showWeb = !showWeb },
                        onPrev = { svc?.send(SpikePlayer.CMD_PREV) },
                        onPlayPause = { svc?.send(if (stats.playing) SpikePlayer.CMD_PAUSE else SpikePlayer.CMD_PLAY) },
                        onNext = { svc?.send(SpikePlayer.CMD_NEXT) },
                        onBattery = ::requestUnrestrictedBattery,
                        onAttachWeb = ::attachWeb,
                        onDetachWeb = ::detachWeb,
                    )
                }
            }
        }
    }

    private fun attachWeb(webView: WebView) {
        (webView.parent as? ViewGroup)?.removeView(webView)
        service?.webContext?.baseContext = this
    }

    private fun detachWeb(webView: WebView) {
        (webView.parent as? ViewGroup)?.removeView(webView)
        service?.webContext?.baseContext = applicationContext
        webView.layout(0, 0, 1280, 800)
    }

    private fun requestUnrestrictedBattery() {
        startActivity(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        )
    }

    override fun onDestroy() {
        service?.webView?.let(::detachWeb)
        unbindService(connection)
        super.onDestroy()
    }
}
