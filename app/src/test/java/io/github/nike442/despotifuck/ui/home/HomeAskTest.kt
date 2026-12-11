package io.github.nike442.despotifuck.ui.home

import io.github.nike442.despotifuck.ui.nav.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeAskTest {
    @Test
    fun homeShown_onlyWhenHomeIsVisible() {
        assertTrue(homeShown(Route.Home, nowPlayingOpen = false, resumed = true))
        assertFalse(homeShown(Route.Home, nowPlayingOpen = true, resumed = true)) // Now Playing covers Home
        assertFalse(homeShown(Route.Home, nowPlayingOpen = false, resumed = false)) // the app is in the background
        assertFalse(homeShown(Route.Settings, nowPlayingOpen = false, resumed = true))
    }

    @Test
    fun logOutDone_blocksAsksUntilLoggedOutIsSeen() {
        val g = AccountGate().logOutDone()
        assertFalse(g.mayAsk(loggedOut = false)) // the login check hasn't caught up yet: the old login still answers
        assertFalse(g.loggedOutSeen().mayAsk(loggedOut = true))
        assertTrue(g.loggedOutSeen().mayAsk(loggedOut = false)) // logged in again
    }

    @Test
    fun logOutDone_startsANewAccount() {
        val g = AccountGate()
        assertTrue(g.mayAsk(loggedOut = false))
        assertEquals(g.account + 1, g.logOutDone().account)
        assertEquals(g.account + 1, g.logOutDone().loggedOutSeen().account)
    }

    @Test
    fun waitOver_afterLogOut_letsHomeAskAgain() {
        // Log out worked but the logged-out check never came: after WAIT_MS Home asks again (as the new account)
        val gate = AccountGate().logOutDone().waitOver()
        assertTrue(gate.mayAsk(loggedOut = false))
        assertEquals(1, gate.account)
        assertEquals(15_000L, AccountGate.WAIT_MS)
    }
}
