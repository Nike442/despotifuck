package io.github.nike442.despotifuck.ui.nav

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

/** A tab's name and icon, shared by the tab bar and Customization's tab order (M7). */
val Tab.label: String
    get() = when (this) {
        Tab.HOME -> "Home"
        Tab.SEARCH -> "Search"
        Tab.LIBRARY -> "Library"
        Tab.SETTINGS -> "Settings"
    }

val Tab.icon: ImageVector
    get() = when (this) {
        Tab.HOME -> Icons.Filled.Home
        Tab.SEARCH -> Icons.Filled.Search
        Tab.LIBRARY -> Icons.AutoMirrored.Filled.List
        Tab.SETTINGS -> Icons.Filled.Settings
    }
