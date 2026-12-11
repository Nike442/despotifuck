package io.github.nike442.despotifuck.ui.home

import io.github.nike442.despotifuck.ui.nav.Route

/** Home is really on screen: its page is on top, Now Playing isn't covering it, and the app is in front. */
fun homeShown(top: Route, nowPlayingOpen: Boolean, resumed: Boolean): Boolean =
    top == Route.Home && !nowPlayingOpen && resumed

/**
 * Whose answers count on Home. Log out starts a new [account] (answers asked before are dropped) and nothing is asked
 * until the login check has seen the logout: until then the old login would still answer.
 */
data class AccountGate(val account: Int = 0, val loggingOut: Boolean = false) {
    fun logOutDone(): AccountGate = AccountGate(account + 1, loggingOut = true)
    fun loggedOutSeen(): AccountGate = copy(loggingOut = false)
    fun mayAsk(loggedOut: Boolean): Boolean = !loggedOut && !loggingOut

    /** Log out worked but the logged-out check never came within [WAIT_MS]: Home may ask again. */
    fun waitOver(): AccountGate = copy(loggingOut = false)

    companion object {
        const val WAIT_MS = 15_000L
    }
}
