package io.github.nike442.despotifuck.ui

import io.github.nike442.despotifuck.spotify.PlaylistHeader
import io.github.nike442.despotifuck.spotify.TrackItem
import io.github.nike442.despotifuck.spotify.TrackPage

/**
 * The songs of one list, loaded [limit] at a time. Pages advance by [limit], not by how many items a page kept
 * (podcast episodes are dropped), and a page that isn't the next one is ignored.
 */
data class TrackPager(
    val limit: Int = 100,
    val items: List<TrackItem> = emptyList(),
    val loadedUpTo: Int = 0,
    val total: Int? = null,
    val contextUri: String? = null,
    val header: PlaylistHeader? = null,
) {
    /** The offset to load next, or null when everything is loaded. */
    fun nextOffset(): Int? = if (total != null && loadedUpTo >= total) null else loadedUpTo

    fun append(p: TrackPage): TrackPager {
        if (p.page.offset != nextOffset()) return this
        return copy(
            items = items + p.page.items,
            loadedUpTo = p.page.offset + limit,
            total = p.page.total,
            contextUri = p.contextUri,
            header = p.header ?: header,
        )
    }
}
