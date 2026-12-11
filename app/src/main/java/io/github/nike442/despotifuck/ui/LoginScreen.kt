package io.github.nike442.despotifuck.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nike442.despotifuck.ui.theme.DsfColors
import io.github.nike442.despotifuck.ui.theme.DsfText
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/**
 * Logged out: Spotify's own login page, full screen, with one tip. Back steps back inside Spotify's pages (out of its
 * "are you a human" check, say); **Start over** loads the login page again from any of its steps.
 */
@Composable
fun LoginScreen(
    session: GeckoSession?,
    canGoBack: Boolean,
    onShown: (GeckoView) -> Unit,
    onHidden: () -> Unit,
    onPageBack: () -> Unit,
    onStartOver: () -> Unit,
) {
    BackHandler(enabled = session != null && canGoBack) { onPageBack() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "If 'Continue with Google' doesn't work, use 'Log in with email code'.",
                style = DsfText.RowSubtitle,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onStartOver) { Text("Start over", color = DsfColors.Accent) }
        }
        if (session != null) {
            key(session) { GeckoHost(session, onShown, onHidden, Modifier.fillMaxWidth().weight(1f)) }
        } else {
            Spinner(Modifier.weight(1f))
        }
    }
}
