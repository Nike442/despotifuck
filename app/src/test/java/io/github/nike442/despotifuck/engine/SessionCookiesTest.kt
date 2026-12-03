package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionCookiesTest {
    @Test
    fun nullOrEmpty_isLoggedOut() {
        assertFalse(SessionCookies.isLoggedIn(null))
        assertFalse(SessionCookies.isLoggedIn(""))
    }

    @Test
    fun spDcPresent_isLoggedIn() {
        assertTrue(SessionCookies.isLoggedIn("sp_t=abc; sp_dc=xyz123; sp_landing=1"))
        assertTrue(SessionCookies.isLoggedIn("sp_dc=xyz123"))
    }

    @Test
    fun lookalikeOrEmptyValue_isLoggedOut() {
        assertFalse(SessionCookies.isLoggedIn("sp_dcx=1; sp_t=abc"))
        assertFalse(SessionCookies.isLoggedIn("sp_dc=; sp_t=abc"))
    }
}
