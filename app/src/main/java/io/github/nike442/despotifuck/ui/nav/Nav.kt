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

/**
 * Where the app is: a stack of screens whose first entry is the current tab's root. [first] is the first tab in
 * Niko's order (M7): where the app opens and where Back from another tab's root lands.
 */
data class Nav(val stack: List<Route>, val first: Tab = Tab.HOME) {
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
    fun select(tab: Tab): Nav = Nav(listOf(root(tab)), first)

    fun push(r: Route): Nav = copy(stack = stack + r)

    /** The same place, with Back now landing on [tab] (the tab order changed). */
    fun withFirst(tab: Tab): Nav = copy(first = tab)

    /** One screen back; from another tab's root to the first tab; null at the first tab's root (the app closes). */
    fun back(): Nav? = when {
        stack.size > 1 -> copy(stack = stack.dropLast(1))
        top != root(first) -> select(first)
        else -> null
    }

    companion object {
        fun start(first: Tab = Tab.HOME) = Nav(listOf(root(first)), first)

        private fun root(tab: Tab): Route = when (tab) {
            Tab.HOME -> Route.Home
            Tab.SEARCH -> Route.Search
            Tab.LIBRARY -> Route.Library
            Tab.SETTINGS -> Route.Settings
        }
    }
}
