package io.github.nike442.despotifuck.ui.playlists

import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UndoRoomTest {
    @Test
    fun undo_clearsAPlainMessageOnScreen() = runTest {
        // 2026-12-13: a 4 s message held the Undo back, so it appeared late
        val host = SnackbarHostState()
        val plain = launch { host.showSnackbar("Couldn't load") }
        runCurrent()
        assertEquals("Couldn't load", host.currentSnackbarData?.visuals?.message)
        host.makeRoomForUndo()
        runCurrent()
        assertNull(host.currentSnackbarData)
        assertTrue(plain.isCompleted)
    }

    @Test
    fun undo_leavesAnotherUndoForItsOwnCode() = runTest {
        // a second change replaces the first one's Undo by cancelling it (PlaylistEdits.offerUndo)
        val host = SnackbarHostState()
        val first = launch { host.showSnackbar("Added", actionLabel = "Undo") }
        runCurrent()
        host.makeRoomForUndo()
        runCurrent()
        assertEquals("Added", host.currentSnackbarData?.visuals?.message)
        first.cancel()
    }

    @Test
    fun undo_withNothingOnScreen_doesNothing() {
        SnackbarHostState().makeRoomForUndo()
    }
}
