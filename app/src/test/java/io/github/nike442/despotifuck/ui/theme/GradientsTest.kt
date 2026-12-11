package io.github.nike442.despotifuck.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GradientsTest {
    private val black = 0xFF000000.toInt()

    @Test
    fun presets_areAboutTen_withUniqueIds() {
        val p = Gradients.presets
        assertTrue("${p.size}", p.size in 8..12)
        assertEquals(p.size, p.map { it.id }.toSet().size)
        assertEquals(Preset("plum", "Plum", SongWash.Default), p.first())
        assertTrue(p.none { it.id == "custom" })
    }

    @Test
    fun presets_areAllReadable() {
        Gradients.presets.forEach {
            assertEquals(it.id, it.wash.top, SongWash.readable(it.wash.top))
            assertEquals(it.id, it.wash.mid, SongWash.readable(it.wash.mid))
            // the lower colour is never lighter than the top
            assertTrue(it.id, SongWash.contrast(it.wash.mid, black) <= SongWash.contrast(it.wash.top, black))
        }
    }

    @Test
    fun byId_findsAPreset_orNull() {
        assertEquals(Gradients.presets[1], Gradients.byId(Gradients.presets[1].id))
        assertEquals(null, Gradients.byId("gone"))
    }
}
