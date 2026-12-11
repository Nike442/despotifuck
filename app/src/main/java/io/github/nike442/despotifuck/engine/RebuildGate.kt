package io.github.nike442.despotifuck.engine

/** Rebuild the player now; [resume]: play the song again at its spot (a fresh page can't on its own). */
data class Rebuild(val reason: String, val resume: Boolean)

/**
 * M6: when Android closes the page while the music is paused and the app is in the background, nothing needs the
 * player yet, so the rebuild waits until the app is opened or play is pressed (Android often closes it again
 * otherwise). While playing, or with the app on screen, it is rebuilt at once, as before. Pure; the service owns it.
 */
class RebuildGate {
    private var lostReason: String? = null

    val due: Boolean get() = lostReason != null

    /** The page was closed or crashed: the rebuild to run now, or null when it is put off. */
    fun pageLost(reason: String, playing: Boolean, appShown: Boolean): Rebuild? {
        if (due) return null // already waiting: one rebuild covers both
        if (playing || appShown) return Rebuild(reason, resume = playing)
        lostReason = reason
        return null
    }

    /** The app came on screen: the waiting rebuild, without playing. */
    fun appShown(): Rebuild? = take(", rebuilt on opening the app", resume = false)

    /** A player command arrived: play rebuilds and plays again; next/previous rebuild (the command itself is dropped). */
    fun command(command: String): Rebuild? = when (command) {
        PlayerCommand.PLAY -> take(", rebuilt on play", resume = true)
        PlayerCommand.NEXT, PlayerCommand.PREV -> take(", rebuilt on play", resume = false)
        else -> null
    }

    private fun take(why: String, resume: Boolean): Rebuild? {
        val reason = lostReason ?: return null
        lostReason = null
        return Rebuild(reason + why, resume)
    }
}
