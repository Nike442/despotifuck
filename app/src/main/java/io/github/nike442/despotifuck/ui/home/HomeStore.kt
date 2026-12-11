package io.github.nike442.despotifuck.ui.home

import android.content.SharedPreferences

/** A small string store; SharedPreferences on the phone, a map in tests. */
interface KeyValue {
    fun get(key: String): String?
    fun put(key: String, value: String)
    fun remove(key: String)
}

fun SharedPreferences.asKeyValue(): KeyValue = object : KeyValue {
    override fun get(key: String): String? = getString(key, null)
    override fun put(key: String, value: String) { edit().putString(key, value).apply() }
    override fun remove(key: String) { edit().remove(key).apply() }
}

/** Keeps the last Home (prefs file [FILE]). */
class HomeStore(private val kv: KeyValue) {
    fun load(): HomeSnapshot? = HomeSnapshot.fromJson(kv.get(KEY))
    fun save(s: HomeSnapshot) = kv.put(KEY, s.toJson())
    fun clear() = kv.remove(KEY)

    companion object {
        const val FILE = "dsf-home"
        const val KEY = "home"
    }
}
