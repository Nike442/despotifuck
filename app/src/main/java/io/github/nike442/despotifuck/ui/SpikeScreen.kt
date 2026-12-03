package io.github.nike442.despotifuck.ui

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
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

class SpikeActions(
    val onToggleWeb: () -> Unit,
    val onToggleFullWeb: () -> Unit,
    val onPrev: () -> Unit,
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onBattery: () -> Unit,
    val onReload: () -> Unit,
    val onTestPage: () -> Unit,
    val onCopyLog: () -> Unit,
    val onToggleDesktop: () -> Unit,
    val onWebShown: (GeckoView) -> Unit,
    val onWebHidden: () -> Unit,
)

@Composable
fun SpikeScreen(stats: SpikeStats, showWeb: Boolean, fullWeb: Boolean, session: GeckoSession?, a: SpikeActions) {
    if (fullWeb && session != null) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = a.onToggleFullWeb) { Text("Exit full screen") }
                OutlinedButton(onClick = a.onCopyLog) { Text("Copy log") }
            }
            key(session) { GeckoHost(session, a, Modifier.fillMaxWidth().weight(1f)) }
        }
        return
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(AppInfo.LABEL + " — spike (Gecko)", fontSize = 22.sp, fontWeight = FontWeight.Bold)

        if (stats.loggedIn == false && !showWeb) {
            Button(onClick = a.onToggleFullWeb, modifier = Modifier.fillMaxWidth()) { Text("Log in", fontSize = 20.sp) }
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
        Text("Audio ads muted: ${stats.adsMuted}   Ad requests blocked: ${stats.requestsBlocked}")
        Text("Player restarts: ${stats.playerRestarts}")

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = a.onPrev) { Text("⏮") }
            Button(onClick = a.onPlayPause) { Text(if (stats.playing) "⏸" else "▶") }
            Button(onClick = a.onNext) { Text("⏭") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = a.onToggleWeb) { Text(if (showWeb) "Hide web player" else "Show web player") }
            OutlinedButton(onClick = a.onToggleFullWeb) { Text("Full screen") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = a.onReload) { Text("Reload") }
            OutlinedButton(onClick = a.onTestPage) { Text("Test page") }
            OutlinedButton(onClick = a.onCopyLog) { Text("Copy log") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = a.onToggleDesktop) { Text("Desktop mode: ${if (stats.desktop) "ON" else "OFF"}") }
            OutlinedButton(onClick = a.onBattery) { Text("Battery: Unrestricted") }
        }

        if (showWeb && session != null) {
            key(session) { GeckoHost(session, a, Modifier.fillMaxWidth().weight(1f)) }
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
 * Shows the service-owned Gecko session. Only one GeckoView may hold a session at a time, so a new host
 * takes it from the previous one, and a host releases it only if it still holds it.
 */
@Composable
private fun GeckoHost(session: GeckoSession, a: SpikeActions, modifier: Modifier) {
    AndroidView(
        factory = { ctx ->
            GeckoView(ctx).also { view ->
                GeckoHosts.attach(view, session)
                a.onWebShown(view)
            }
        },
        onRelease = { view ->
            if (GeckoHosts.detach(view)) a.onWebHidden()
        },
        modifier = modifier,
    )
}

private object GeckoHosts {
    private var current: GeckoView? = null

    fun attach(view: GeckoView, session: GeckoSession) {
        current?.let { if (it !== view) it.releaseSession() }
        view.setSession(session)
        current = view
    }

    /** Returns true if this view was the one holding the session. */
    fun detach(view: GeckoView): Boolean {
        if (current !== view) return false
        view.releaseSession()
        current = null
        return true
    }
}
