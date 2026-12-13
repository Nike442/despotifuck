package io.github.nike442.despotifuck.ui

/**
 * Pages kept while Back can still reach them (an artist page under one of its albums), so Back shows them as they
 * were instead of loading them again (before 2026-12-13 the artist page reloaded and jumped to the top).
 */
class PageMemory<K, V> {
    private val pages = mutableMapOf<K, V>()

    operator fun get(key: K): V? = pages[key]

    fun put(key: K, value: V) {
        pages[key] = value
    }

    /** Forgets every page but [keys] (the pages still open, under the one on screen). */
    fun keepOnly(keys: Set<K>) {
        pages.keys.retainAll(keys)
    }
}
