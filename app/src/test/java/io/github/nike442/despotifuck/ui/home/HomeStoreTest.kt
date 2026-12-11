package io.github.nike442.despotifuck.ui.home

import io.github.nike442.despotifuck.spotify.HomeTile
import io.github.nike442.despotifuck.spotify.PlaylistSummary
import io.github.nike442.despotifuck.spotify.TileKind
import io.github.nike442.despotifuck.ui.LoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val tile1 = HomeTile(TileKind.Playlist, "spotify:playlist:p1", "Gym", "https://i/p1")
private val tile2 = HomeTile(TileKind.Liked, "spotify:user:u:collection", "Liked Songs", null)
private val pl1 = PlaylistSummary("spotify:playlist:p1", "Gym", "Niko", "https://i/p1")
private val pl2 = PlaylistSummary("spotify:playlist:p2", "Chill", "Niko", null)
private val saved = HomeSnapshot(listOf(tile1), listOf(pl1))

class MapKeyValue : KeyValue {
    val map = mutableMapOf<String, String>()
    override fun get(key: String): String? = map[key]
    override fun put(key: String, value: String) { map[key] = value }
    override fun remove(key: String) { map.remove(key) }
}

class HomeStoreTest {
    @Test
    fun save_thenLoad() {
        val store = HomeStore(MapKeyValue())
        store.save(saved)
        assertEquals(saved, store.load())
    }

    @Test
    fun clear_forgetsIt() {
        val kv = MapKeyValue()
        val store = HomeStore(kv)
        store.save(saved)
        store.clear()
        assertNull(store.load())
        assertTrue(kv.map.isEmpty())
    }

    @Test
    fun load_damaged_isNull() {
        val kv = MapKeyValue()
        kv.put("home", "{")
        assertNull(HomeStore(kv).load())
    }
}
