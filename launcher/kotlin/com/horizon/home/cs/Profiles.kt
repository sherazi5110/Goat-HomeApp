package com.horizon.home.cs

import org.json.JSONArray
import org.json.JSONObject

/**
 * Viewer profiles. The list is shared, and each extension remembers which profile it is using, so the same
 * extension can be "Dad" while another is "Kids". Every profile keeps its own data: Continue watching, My list,
 * watched marks and the catalogue layout (Edit catalogue).
 */
object Profiles {
    data class Profile(val id: String, val name: String, val color: Int)

    /** Avatar colours. */
    val colors = listOf(0xFFE50914.toInt(), 0xFF2563EB.toInt(), 0xFF16A34A.toInt(), 0xFFF59E0B.toInt(),
        0xFF9333EA.toInt(), 0xFFDB2777.toInt(), 0xFF0891B2.toInt(), 0xFF64748B.toInt())

    const val DEFAULT = "default"
    private val prefs get() = App.context.getSharedPreferences("cs_profiles", 0)
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

    fun onChange(listener: () -> Unit): () -> Unit { listeners += listener; return { listeners -= listener } }
    private fun changed() = listeners.forEach { it() }

    fun all(): List<Profile> {
        val arr = runCatching { JSONArray(prefs.getString("list", null) ?: return listOf(Profile(DEFAULT, "Me", colors[0]))) }
            .getOrNull() ?: return listOf(Profile(DEFAULT, "Me", colors[0]))
        val list = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map { Profile(it.getString("id"), it.getString("name"), it.optInt("color", colors[0])) }
        return list.ifEmpty { listOf(Profile(DEFAULT, "Me", colors[0])) }
    }

    private fun save(list: List<Profile>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("color", it.color)) }
        prefs.edit().putString("list", arr.toString()).apply()
        changed()
    }

    /** The profile [apiName] is using. */
    fun activeFor(apiName: String): Profile {
        val all = all()
        val id = prefs.getString("active:$apiName", null)
        return all.firstOrNull { it.id == id } ?: all.first()
    }

    fun setActive(apiName: String, id: String) { prefs.edit().putString("active:$apiName", id).apply(); changed() }

    fun add(name: String): Profile {
        val list = all()
        val p = Profile(java.util.UUID.randomUUID().toString().take(8), name.ifBlank { "Profile ${list.size + 1}" }, colors[list.size % colors.size])
        save(list + p)
        return p
    }

    fun update(p: Profile) = save(all().map { if (it.id == p.id) p else it })

    /** Removes a profile (never the last one) and its data. Extensions using it go back to the first profile. */
    fun remove(id: String) {
        val list = all()
        if (list.size <= 1) return
        save(list.filterNot { it.id == id })
        listOf("library", "home_catalogs").forEach { App.context.deleteSharedPreferences(file(it, id)) }
    }

    /** The preferences file of [base] data for profile [id] (the first profile keeps the original names). */
    fun file(base: String, id: String): String = if (id == DEFAULT) base else "${base}_$id"
}
