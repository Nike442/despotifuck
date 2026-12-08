package io.github.nike442.despotifuck.spotify

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ModelsTest {
    @Test
    fun me_parses() {
        assertEquals(
            Me("fixtureuser", "Fixture Name"),
            Models.me(JSONObject("""{"v":1,"userId":"fixtureuser","name":"Fixture Name"}""")),
        )
    }

    @Test
    fun wrongVersion_throws() {
        assertThrows(IllegalArgumentException::class.java) {
            Models.me(JSONObject("""{"v":2,"userId":"fixtureuser","name":"Fixture Name"}"""))
        }
    }

    @Test
    fun missingField_throws() {
        assertThrows(IllegalArgumentException::class.java) {
            Models.me(JSONObject("""{"v":1,"name":"Fixture Name"}"""))
        }
    }
}
