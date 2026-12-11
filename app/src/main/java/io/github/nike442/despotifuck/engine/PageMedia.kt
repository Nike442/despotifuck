package io.github.nike442.despotifuck.engine

/**
 * The song state the page reported last (GeckoEngine's), built up from Gecko's separate media callbacks. Kept apart
 * so Log out can forget it: otherwise the old page's late pause would put the old song back on the card (M6 review).
 */
class PageMedia {
    var state = MediaState()
        private set

    fun update(change: (MediaState) -> MediaState): MediaState {
        state = change(state)
        return state
    }

    fun forget() {
        state = MediaState()
    }
}
