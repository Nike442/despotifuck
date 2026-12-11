package io.github.nike442.despotifuck.engine

/** What a sound rule asks the player to do (M7). */
enum class SoundAction { PAUSE, PLAY, NONE }

/** How long after the volume pause turning the volume up still plays the song again (Niko, 2026-12-11). */
const val VOLUME_RESUME_MS = 300_000L

/**
 * M7 "Pause at zero volume": the media volume reaching zero while the song plays pauses it; turning the volume up
 * again within [windowMs] plays it again, but only on the same sound output and if nothing happened since. Anything
 * else ([cancel]: a press, the output changing, another app's sound, Log out) forgets the pause.
 */
class VolumeRule(private val windowMs: Long = VOLUME_RESUME_MS) {
    private var pausedAt: Long? = null
    private var pausedOutput: String? = null
    private var fewestPlayers: Int? = null

    /** A volume pause that turning the volume up would undo. */
    val pending: Boolean get() = pausedAt != null

    fun volumeChanged(volume: Int, playing: Boolean, output: String, nowMs: Long, enabled: Boolean): SoundAction {
        if (!enabled) {
            cancel()
            return SoundAction.NONE
        }
        if (volume <= 0) {
            if (pending || !playing) return SoundAction.NONE
            pausedAt = nowMs
            pausedOutput = output
            fewestPlayers = null
            return SoundAction.PAUSE
        }
        val at = pausedAt ?: return SoundAction.NONE
        val resume = !playing && output == pausedOutput && nowMs - at < windowMs
        cancel()
        return if (resume) SoundAction.PLAY else SoundAction.NONE
    }

    /**
     * How many players are making media sound now (Android lists them without saying whose). Our own paused player
     * may stay listed or drop out; any rise above the fewest seen since the pause is another app's sound.
     */
    fun playersChanged(active: Int) {
        if (!pending) return
        val fewest = fewestPlayers
        if (fewest == null || active < fewest) fewestPlayers = active
        else if (active > fewest) cancel()
    }

    fun cancel() {
        pausedAt = null
        pausedOutput = null
        fewestPlayers = null
    }
}

/** M7 "Pause when headphones disconnect": only while the song plays; reconnecting doesn't play it again. */
fun pauseOnNoisy(enabled: Boolean, playing: Boolean): Boolean = enabled && playing
