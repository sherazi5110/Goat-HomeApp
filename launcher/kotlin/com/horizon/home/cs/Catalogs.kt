package com.horizon.home.cs

import android.content.SharedPreferences
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageData
import org.json.JSONArray

/**
 * What an extension's page shows (Stream Goat's Catalogs). Each extension's catalogs are its `mainPage` sections;
 * Edit catalogue hides and reorders them, separately for each profile. Catalogs are stored by name, so an
 * extension update that adds a catalog shows it (at the end) and one that removes a catalog simply drops it.
 */
object Catalogs {
    data class Entry(val index: Int, val section: MainPageData, val enabled: Boolean)

    /** Each profile has its own layout (the profile the extension is set to). */
    private fun prefs(api: MainAPI): SharedPreferences =
        App.context.getSharedPreferences(Profiles.file("home_catalogs", Profiles.activeFor(api.name).id), 0)

    private val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

    /** Returns a function that unregisters the listener. */
    fun onChange(listener: () -> Unit): () -> Unit {
        listeners += listener
        return { listeners -= listener }
    }

    private fun changed() = listeners.toList().forEach { it() }

    private fun list(p: SharedPreferences, key: String): List<String> = p.getString(key, null)?.let { raw ->
        runCatching { JSONArray(raw).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrNull()
    }.orEmpty()

    /** Every catalog of [api] in the user's order, with its original index and on/off state. */
    fun all(api: MainAPI): List<Entry> {
        val p = prefs(api)
        val disabled = list(p, "disabled:${api.name}").toSet()
        val order = list(p, "order:${api.name}").withIndex().associate { it.value to it.index }
        return api.mainPage.withIndex()
            .sortedBy { (i, s) -> order[s.name] ?: (order.size + i) }
            .map { (i, s) -> Entry(i, s, s.name !in disabled) }
    }

    /** The catalogs to load for [api]: enabled ones, in order. */
    fun enabled(api: MainAPI): List<Entry> = all(api).filter { it.enabled }

    fun save(api: MainAPI, entries: List<Entry>) {
        prefs(api).edit()
            .putString("order:${api.name}", JSONArray(entries.map { it.section.name }).toString())
            .putString("disabled:${api.name}", JSONArray(entries.filter { !it.enabled }.map { it.section.name }).toString())
            .apply()
        changed()
    }

    fun reset(api: MainAPI) {
        prefs(api).edit().remove("order:${api.name}").remove("disabled:${api.name}").apply()
        changed()
    }
}
