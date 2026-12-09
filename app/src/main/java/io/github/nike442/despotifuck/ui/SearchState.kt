package io.github.nike442.despotifuck.ui

import io.github.nike442.despotifuck.spotify.CallResult
import io.github.nike442.despotifuck.spotify.SearchResults

/** What gets sent for what was typed: spaces trimmed and collapsed, at most [MAX] characters; null when blank. */
object SearchQuery {
    const val MAX = 100

    private val SPACES = Regex("\\s+")

    fun of(raw: String): String? {
        var q = raw.trim().replace(SPACES, " ")
        if (q.length > MAX) {
            // never cut an emoji (two chars) in half
            q = q.take(if (Character.isHighSurrogate(q[MAX - 1])) MAX - 1 else MAX).trimEnd()
        }
        return q.ifEmpty { null }
    }
}

/**
 * The search box and what it shows. Answers arrive late and out of order: only those for the query of the current
 * [text] are kept, so an older, slower answer never replaces a newer one.
 */
data class SearchState(val text: String = "", val results: SearchResults? = null, val error: String? = null) {
    /** The query for [text]; null when nothing is typed. */
    val query: String? get() = SearchQuery.of(text)

    fun typed(text: String): SearchState {
        val q = SearchQuery.of(text)
        return when {
            q == null -> SearchState(text)
            q == query -> copy(text = text)
            else -> SearchState(text)
        }
    }

    fun accept(r: SearchResults): SearchState = if (r.query == query) copy(results = r, error = null) else this

    fun failed(query: String, error: String): SearchState = if (query == this.query) copy(error = error) else this
}

/**
 * One search for [query]. The answer is applied through [update] to the newest state, not to the one the search
 * started from: a key pressed while it ran (a space, the same words) stays typed. True when the answer is shown.
 */
suspend fun searchOnce(
    query: String,
    search: suspend (String) -> CallResult<SearchResults>,
    update: ((SearchState) -> SearchState) -> Unit,
): Boolean {
    var shown = false
    when (val r = search(query)) {
        is CallResult.Ok -> update { s -> s.accept(r.value).also { shown = it.results === r.value } }
        is CallResult.Failed -> update { s -> s.failed(query, r.error) }
    }
    return shown
}
