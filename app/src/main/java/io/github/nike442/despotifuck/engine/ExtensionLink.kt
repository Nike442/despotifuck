package io.github.nike442.despotifuck.engine

/**
 * The engine's connection to its built-in extension. GeckoView keeps one runtime per process, and the extension lives
 * on with it when Android stops the music service (an app left in the background) and later starts a new one in the
 * same process. So the closing engine hangs up, and refuses the extension's later tries: the extension tries again
 * every 2 s and reaches the new engine. Before this (2026-12-13) it stayed wired to the closed engine: every call
 * failed "no-bridge" and the app showed "Starting Spotify…" until it was swiped away. Pure; [hangUp] disconnects a port.
 */
class ExtensionLink<P : Any>(private val hangUp: (P) -> Unit) {
    var port: P? = null
        private set
    private var closed = false

    /** The extension connected: false (and hung up) once this engine is closed. */
    fun connected(p: P): Boolean {
        if (closed) {
            hangUp(p)
            return false
        }
        port = p
        return true
    }

    /** The extension hung up (it reconnects by itself). */
    fun disconnected(p: P) {
        if (port === p) port = null
    }

    /** The engine is closing: hang up, so the extension connects again, to the next engine. */
    fun close() {
        closed = true
        port?.let(hangUp)
        port = null
    }
}
