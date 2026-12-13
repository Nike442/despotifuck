package io.github.nike442.despotifuck.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtensionLinkTest {
    private class Port(val name: String)

    private val hungUp = mutableListOf<String>()
    private val link = ExtensionLink<Port> { hungUp += it.name }

    @Test
    fun connected_keepsThePort() {
        val a = Port("a")
        assertTrue(link.connected(a))
        assertSame(a, link.port)
        assertEquals(emptyList<String>(), hungUp)
    }

    @Test
    fun close_hangsUpTheExtension() {
        // 2026-12-13: Android stopped the music service and started a new one in the same process; the extension
        // stayed wired to the closed engine, so every call failed "no-bridge" and the app said "Starting Spotify…"
        link.connected(Port("a"))
        link.close()
        assertEquals(listOf("a"), hungUp)
        assertNull(link.port)
    }

    @Test
    fun afterClose_aNewConnectionIsHungUp() {
        // the extension tries again every 2 s: it must reach the next engine, not this closed one
        link.close()
        val b = Port("b")
        assertFalse(link.connected(b))
        assertEquals(listOf("b"), hungUp)
        assertNull(link.port)
    }

    @Test
    fun close_withNoConnection_hangsUpNothing() {
        link.close()
        assertEquals(emptyList<String>(), hungUp)
    }

    @Test
    fun disconnected_forgetsOnlyThatPort() {
        val a = Port("a")
        link.connected(a)
        link.disconnected(Port("other"))
        assertSame(a, link.port)
        link.disconnected(a)
        assertNull(link.port)
    }
}
