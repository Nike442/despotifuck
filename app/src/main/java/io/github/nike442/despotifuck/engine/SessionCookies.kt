package io.github.nike442.despotifuck.engine

/** Spotify keeps the login session in the `sp_dc` cookie on open.spotify.com. */
object SessionCookies {
    private const val SESSION_COOKIE = "sp_dc"

    fun isLoggedIn(cookieHeader: String?): Boolean =
        cookieHeader.orEmpty().split(';').any { part ->
            val name = part.substringBefore('=').trim()
            val value = part.substringAfter('=', "").trim()
            name == SESSION_COOKIE && value.isNotEmpty()
        }
}
