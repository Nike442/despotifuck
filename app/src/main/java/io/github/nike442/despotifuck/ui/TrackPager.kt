package io.github.nike442.despotifuck.ui

import io.github.nike442.despotifuck.spotify.PlaylistHeader
import io.github.nike442.despotifuck.spotify.TrackItem
import io.github.nike442.despotifuck.spotify.TrackPage

/**
 * The songs of one list, asked for [limit] at a time. Pages advance by what Spotify sent (Page.next), not by how
 * many songs a page kept (podcast episodes are dropped) nor by what was asked; an empty page ends the list.
 * A page that isn't the next one is ignored.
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
            loadedUpTo = if (p.page.next > p.page.offset) p.page.next else maxOf(p.page.total, p.page.offset),
            total = p.page.total,
            contextUri = p.contextUri,
            header = p.header ?: header,
        )
    }

    /**
     * The page asked for at [askedAt] arrived. STALE: the list changed while it was on its way (an edit), so ask
     * again at the new offset; WRONG: Spotify answered with another page than asked.
     */
    fun take(p: TrackPage, askedAt: Int): Pair<TrackPager, PageFit> {
        if (askedAt != nextOffset()) return this to PageFit.STALE
        val next = append(p)
        return if (next == this) this to PageFit.WRONG else next to PageFit.ADDED
    }

    // M3b: Niko's edits. Spotify's list shifts the same way, so the next page still starts at the right song.

    /** The row at [index] gone, with every other loaded copy of its song (Spotify removes by song). */
    fun without(index: Int): TrackPager {
        val uri = items.getOrNull(index)?.uri ?: return this
        val kept = items.filter { it.uri != uri }
        val gone = items.size - kept.size
        return copy(items = kept, loadedUpTo = maxOf(0, loadedUpTo - gone), total = total?.let { maxOf(0, it - gone) })
    }

    /** [item] put in at [at] (clamped to the list), as Undo of a removal does. */
    fun inserted(item: TrackItem, at: Int): TrackPager {
        val i = at.coerceIn(0, items.size)
        return copy(items = items.toMutableList().apply { add(i, item) }, loadedUpTo = loadedUpTo + 1, total = total?.plus(1))
    }

    /** [item] added at the end of the playlist: shown once everything is loaded, otherwise only counted. */
    fun appended(item: TrackItem): TrackPager =
        if (nextOffset() == null) copy(items = items + item, loadedUpTo = loadedUpTo + 1, total = total?.plus(1))
        else copy(total = total?.plus(1))
}

enum class PageFit { ADDED, STALE, WRONG }
