package io.github.nike442.despotifuck.engine

/** Commands for the hidden player, from the app's own buttons and from the system media controls. */
object PlayerCommand {
    const val PLAY = """{"cmd":"play"}"""
    const val PAUSE = """{"cmd":"pause"}"""
    const val NEXT = """{"cmd":"next"}"""
    const val PREV = """{"cmd":"prev"}"""
}
