package io.github.nike442.despotifuck.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/**
 * Shows the service-owned Gecko session. Only one GeckoView may hold a session at a time, so a new host
 * takes it from the previous one, and a host releases it only if it still holds it.
 */
@Composable
fun GeckoHost(session: GeckoSession, onShown: (GeckoView) -> Unit, onHidden: () -> Unit, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx ->
            GeckoView(ctx).also { view ->
                GeckoHosts.attach(view, session)
                onShown(view)
            }
        },
        onRelease = { view ->
            if (GeckoHosts.detach(view)) onHidden()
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
