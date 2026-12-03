package io.github.nike442.despotifuck.engine

import android.content.Context
import java.net.URI

/**
 * Decides which web-player requests to block.
 *
 * Rule syntax (one per line, see assets/adblock/rules.txt):
 *  - `host:<domain>`            blocks that domain and every subdomain
 *  - `path:<host>|<pathPrefix>` blocks URLs on exactly <host> whose path starts with <pathPrefix>
 *  - `#` comments and blank lines are ignored
 */
class AdFilter(rules: List<String>) {

    private val blockedHosts: List<String>
    private val blockedPaths: List<Pair<String, String>>

    init {
        val hosts = mutableListOf<String>()
        val paths = mutableListOf<Pair<String, String>>()
        for (raw in rules) {
            val line = raw.trim()
            when {
                line.isEmpty() || line.startsWith("#") -> Unit
                line.startsWith("host:") ->
                    line.removePrefix("host:").trim().lowercase().takeIf { it.isNotEmpty() }?.let(hosts::add)
                line.startsWith("path:") -> {
                    val body = line.removePrefix("path:")
                    val sep = body.indexOf('|')
                    if (sep > 0) paths += body.substring(0, sep).trim().lowercase() to body.substring(sep + 1).trim()
                }
            }
        }
        blockedHosts = hosts
        blockedPaths = paths
    }

    fun shouldBlock(url: String): Boolean {
        val uri = try {
            URI(url)
        } catch (e: Exception) {
            return false
        }
        val host = uri.host?.lowercase() ?: return false
        if (blockedHosts.any { host == it || host.endsWith(".$it") }) return true
        val path = uri.rawPath ?: ""
        return blockedPaths.any { (h, prefix) -> host == h && path.startsWith(prefix) }
    }

    companion object {
        const val ASSET_PATH = "adblock/rules.txt"

        fun fromAsset(context: Context): AdFilter =
            AdFilter(context.assets.open(ASSET_PATH).bufferedReader().use { it.readLines() })
    }
}
