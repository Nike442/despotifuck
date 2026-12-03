package io.github.nike442.despotifuck.ui

import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.nike442.despotifuck.AppInfo
import io.github.nike442.despotifuck.engine.SpikeStats

@Composable
fun SpikeScreen(
    stats: SpikeStats,
    showWeb: Boolean,
    webView: WebView?,
    onToggleWeb: () -> Unit,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onBattery: () -> Unit,
    onAttachWeb: (WebView) -> Unit,
    onDetachWeb: (WebView) -> Unit,
    onReload: () -> Unit,
    onTestPage: () -> Unit,
    onCopyLog: () -> Unit,
    onInspect: () -> Unit,
    onToggleMobileUa: () -> Unit,
    fullWeb: Boolean,
    onToggleFullWeb: () -> Unit,
    onToggleSoftware: () -> Unit,
    onForceShow: () -> Unit,
) {
    if (fullWeb && webView != null) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onToggleFullWeb) { Text("Exit full screen") }
                OutlinedButton(onClick = onInspect) { Text("Inspect") }
                OutlinedButton(onClick = onCopyLog) { Text("Copy log") }
            }
            Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onForceShow) { Text("Force show") }
                OutlinedButton(onClick = onToggleSoftware) {
                    Text("Software drawing: ${if (stats.softwareRender) "ON" else "OFF"}")
                }
            }
            key(webView) { WebHost(webView, onAttachWeb, onDetachWeb, Modifier.fillMaxWidth().weight(1f)) }
        }
        return
    }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(AppInfo.LABEL + " — spike", fontSize = 22.sp, fontWeight = FontWeight.Bold)

        if (stats.loggedIn == false && !showWeb) {
            Button(onClick = onToggleWeb, modifier = Modifier.fillMaxWidth()) { Text("Log in", fontSize = 20.sp) }
        }

        Text(
            "Status: " + when (stats.loggedIn) {
                true -> "Logged in"
                false -> "Logged out"
                null -> "Loading…"
            }
        )
        Text("Now: ${stats.title.ifEmpty { "—" }} · ${stats.artist}", style = MaterialTheme.typography.titleMedium)
        Text("Playing: ${if (stats.playing) "yes" else "no"}")
        Text("Track changes: ${stats.trackChanges}   (screen off: ${stats.trackChangesScreenOff})")
        Text("Ads seen: ${stats.adsSeen}   Requests blocked: ${stats.requestsBlocked}   Player restarts: ${stats.rendererRestarts}")

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onPrev) { Text("⏮") }
            Button(onClick = onPlayPause) { Text(if (stats.playing) "⏸" else "▶") }
            Button(onClick = onNext) { Text("⏭") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onToggleWeb) { Text(if (showWeb) "Hide web player" else "Show web player") }
            OutlinedButton(onClick = onBattery) { Text("Battery: set Unrestricted") }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onReload) { Text("Reload") }
            OutlinedButton(onClick = onTestPage) { Text("Test page") }
            OutlinedButton(onClick = onCopyLog) { Text("Copy log") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onInspect) { Text("Inspect page") }
            OutlinedButton(onClick = onToggleMobileUa) { Text("Desktop mode: ${if (stats.desktopUa) "ON" else "OFF"}") }
        }
        OutlinedButton(onClick = onToggleFullWeb) { Text("Full-screen web player") }

        if (showWeb && webView != null) {
            key(webView) { WebHost(webView, onAttachWeb, onDetachWeb, Modifier.fillMaxWidth().weight(1f)) }
            LazyColumn(Modifier.fillMaxWidth().height(140.dp)) {
                items(stats.log.asReversed()) { line -> Text(line, fontSize = 10.sp) }
            }
        } else {
            LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
                items(stats.log.asReversed()) { line -> Text(line, fontSize = 11.sp) }
            }
        }
    }
}

/**
 * Hosts the service-owned WebView inside a per-composable container. Removing it only from *this*
 * container on release avoids the race where an old host's release detached the WebView from the new host.
 */
@Composable
private fun WebHost(
    webView: WebView,
    onAttach: (WebView) -> Unit,
    onDetach: (WebView) -> Unit,
    modifier: Modifier,
) {
    AndroidView(
        factory = { ctx ->
            android.widget.FrameLayout(ctx).also { container ->
                (webView.parent as? android.view.ViewGroup)?.removeView(webView)
                container.addView(webView, android.view.ViewGroup.LayoutParams(-1, -1))
                onAttach(webView)
            }
        },
        onRelease = { container ->
            if (webView.parent === container) {
                container.removeView(webView)
                onDetach(webView)
            }
        },
        modifier = modifier,
    )
}
