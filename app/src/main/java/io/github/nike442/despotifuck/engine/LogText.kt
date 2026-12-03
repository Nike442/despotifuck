package io.github.nike442.despotifuck.engine

/** host + path, max 90 chars, no query string (keeps tokens and emails out of the log). */
internal fun shortUrl(url: String): String {
    val noQuery = url.substringBefore('?').substringAfter("://")
    return if (noQuery.length > 90) noQuery.take(90) + "…" else noQuery
}
