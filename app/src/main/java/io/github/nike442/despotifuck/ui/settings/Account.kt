package io.github.nike442.despotifuck.ui.settings

import io.github.nike442.despotifuck.ui.home.HomeStore
import io.github.nike442.despotifuck.ui.home.KeyValue
import io.github.nike442.despotifuck.ui.playlists.PlaylistEdits

/** The prefs file and key of M3b's "recently used" playlist order. */
const val PLAYLISTS_PREFS = "dsf-playlists"

/** Log out: forget what the app kept on the phone about the account (the saved Home, the recent playlist order). */
fun forgetAccount(home: HomeStore, recent: KeyValue) {
    home.clear()
    recent.remove(PlaylistEdits.KEY)
}
