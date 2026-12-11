package io.github.nike442.despotifuck.ui.theme

/** A ready-made background gradient (M7). */
data class Preset(val id: String, val name: String, val wash: Wash)

/**
 * The ready-made gradients Niko can pick when the song's colours are off (M7). Each is already readable: its top
 * keeps the grey text at ≥ 4.5:1 and its lower colour is never lighter than the top (GradientsTest).
 */
object Gradients {
    val presets: List<Preset> = listOf(
        Preset("plum", "Plum", SongWash.Default),
        Preset("ocean", "Ocean", Wash(0xFF0D3B5F.toInt(), 0xFF0A2240.toInt())),
        Preset("forest", "Forest", Wash(0xFF17422E.toInt(), 0xFF0F2A1F.toInt())),
        Preset("sunset", "Sunset", Wash(0xFF652615.toInt(), 0xFF4A1A2E.toInt())),
        Preset("midnight", "Midnight", Wash(0xFF232A66.toInt(), 0xFF10143A.toInt())),
        Preset("wine", "Wine", Wash(0xFF661030.toInt(), 0xFF2E0A1C.toInt())),
        Preset("teal", "Teal", Wash(0xFF0C3F44.toInt(), 0xFF0A2A36.toInt())),
        Preset("ember", "Ember", Wash(0xFF593008.toInt(), 0xFF3A1A0A.toInt())),
        Preset("violet", "Violet", Wash(0xFF46237A.toInt(), 0xFF221447.toInt())),
        Preset("slate", "Slate", Wash(0xFF323A48.toInt(), 0xFF1A1D26.toInt())),
        Preset("rose", "Rose", Wash(0xFF5C2544.toInt(), 0xFF3A1A30.toInt())),
    )

    fun byId(id: String): Preset? = presets.firstOrNull { it.id == id }
}
