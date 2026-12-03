package io.github.nike442.despotifuck.engine

import androidx.media3.common.C
import org.junit.Assert.assertEquals
import org.junit.Test

class SpikePlayerStateTest {
    private fun state(positionMs: Long = 1_000, durationMs: Long = 200_000) =
        PageMessage.State("T", "A", "B", "u", true, positionMs, durationMs, false)

    @Test
    fun snapshot_mapsFields() {
        assertEquals(
            PlayerSnapshot("T", "A", "u", true, 1_000, 200_000),
            SpikePlayer.toPlayerSnapshot(state()),
        )
    }

    @Test
    fun snapshot_negativeOrZeroDuration_becomesUnknown() {
        assertEquals(C.TIME_UNSET, SpikePlayer.toPlayerSnapshot(state(durationMs = 0)).durationMs)
        assertEquals(C.TIME_UNSET, SpikePlayer.toPlayerSnapshot(state(durationMs = -5)).durationMs)
    }

    @Test
    fun snapshot_positionClampedToDuration() {
        assertEquals(200_000L, SpikePlayer.toPlayerSnapshot(state(positionMs = 250_000)).positionMs)
    }

    @Test
    fun snapshot_negativePosition_becomesZero() {
        assertEquals(0L, SpikePlayer.toPlayerSnapshot(state(positionMs = -1)).positionMs)
    }
}
