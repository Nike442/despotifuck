package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RebuildGateTest {
    private val lost = "page process killed by Android"

    private fun dueGate() = RebuildGate().also { assertNull(it.pageLost(lost, playing = false, appShown = false)) }

    @Test
    fun pageLostWhilePausedInBackground_isPutOff() {
        val gate = RebuildGate()
        assertNull(gate.pageLost(lost, playing = false, appShown = false))
        assertTrue(gate.due)
    }

    @Test
    fun pageLostWhilePlaying_rebuildsNowAndResumes() {
        val gate = RebuildGate()
        assertEquals(Rebuild(lost, resume = true), gate.pageLost(lost, playing = true, appShown = false))
        assertFalse(gate.due)
    }

    @Test
    fun pageLostWithAppShown_rebuildsNow() {
        val gate = RebuildGate()
        assertEquals(Rebuild(lost, resume = false), gate.pageLost(lost, playing = false, appShown = true))
        assertFalse(gate.due)
    }

    @Test
    fun appShownWhileDue_rebuildsWithoutResume() {
        val gate = dueGate()
        assertEquals(Rebuild("$lost, rebuilt on opening the app", resume = false), gate.appShown())
        assertFalse(gate.due)
        assertNull(gate.appShown())
    }

    @Test
    fun playWhileDue_rebuildsAndResumes() {
        val gate = dueGate()
        assertEquals(Rebuild("$lost, rebuilt on play", resume = true), gate.command(PlayerCommand.PLAY))
        assertFalse(gate.due)
    }

    @Test
    fun nextWhileDue_rebuildsWithoutResume() {
        assertEquals(Rebuild("$lost, rebuilt on play", resume = false), dueGate().command(PlayerCommand.NEXT))
        assertEquals(Rebuild("$lost, rebuilt on play", resume = false), dueGate().command(PlayerCommand.PREV))
    }

    @Test
    fun pauseWhileDue_staysDue() {
        val gate = dueGate()
        assertNull(gate.command(PlayerCommand.PAUSE))
        assertNull(gate.command("""{"cmd":"seek","ms":1000}"""))
        assertTrue(gate.due)
    }

    @Test
    fun secondLossWhileDue_isStillOneRebuild() {
        val gate = dueGate()
        assertNull(gate.pageLost("page process crashed", playing = false, appShown = false))
        assertEquals(false, gate.appShown()?.resume)
        assertNull(gate.appShown())
        assertNull(gate.command(PlayerCommand.PLAY))
    }

    @Test
    fun nothingDue_commandsPassThrough() {
        val gate = RebuildGate()
        listOf(PlayerCommand.PLAY, PlayerCommand.PAUSE, PlayerCommand.NEXT, PlayerCommand.PREV).forEach { assertNull(gate.command(it)) }
    }

    @Test
    fun appShownWithNothingDue_isNull() {
        assertNull(RebuildGate().appShown())
    }
}
