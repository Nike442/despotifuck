package io.github.nike442.despotifuck.ui.nav

enum class Tab { HOME, SEARCH, LIBRARY, SETTINGS }

sealed interface Route {
    data object Home : Route
    data object Search : Route
    data object Library : Route
    data class Playlist(val uri: String, val name: String) : Route
    data object Liked : Route
    data class Artist(val uri: String, val name: String) : Route
    data class Album(val uri: String, val name: String) : Route
    data class SearchSongs(val query: String) : Route
    data object Debug : Route
    data object Settings : Route
    data object Customization : Route
    data object CustomColours : Route
}

/** Where the app is: a stack of screens whose first entry is the current tab's root. */
data class Nav(val stack: List<Route>) {
    init {
        require(stack.isNotEmpty()) { "empty navigation stack" }
    }

    val top: Route get() = stack.last()

    val tab: Tab
        get() = when (stack.first()) {
            Route.Search -> Tab.SEARCH
            Route.Library -> Tab.LIBRARY
            Route.Settings -> Tab.SETTINGS
            else -> Tab.HOME
        }

    /** That tab's root alone (also when it is already the current tab). */
    fun select(tab: Tab): Nav = Nav(listOf(root(tab)))

    fun push(r: Route): Nav = Nav(stack + r)

    /** One screen back; from another tab's root to Home; null at Home's root (the app closes). */
    fun back(): Nav? = when {
        stack.size > 1 -> Nav(stack.dropLast(1))
        top != Route.Home -> start()
        else -> null
    }

    companion object {
        fun start() = Nav(listOf(Route.Home))

        private fun root(tab: Tab): Route = when (tab) {
            Tab.HOME -> Route.Home
            Tab.SEARCH -> Route.Search
            Tab.LIBRARY -> Route.Library
            Tab.SETTINGS -> Route.Settings
        }
    }
}
