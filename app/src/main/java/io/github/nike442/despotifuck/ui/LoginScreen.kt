package io.github.nike442.despotifuck.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.nike442.despotifuck.ui.theme.DsfText
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/** Logged out: Spotify's own login page, full screen, with one tip. */
@Composable
fun LoginScreen(session: GeckoSession?, onShown: (GeckoView) -> Unit, onHidden: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Text(
            "If 'Continue with Google' doesn't work, use 'Log in with email code'.",
            style = DsfText.RowSubtitle,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
        if (session != null) {
            key(session) { GeckoHost(session, onShown, onHidden, Modifier.fillMaxWidth().weight(1f)) }
        } else {
            Spinner(Modifier.weight(1f))
        }
    }
}
