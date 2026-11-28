package com.goat.home.cs

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.module.kotlin.readValue
import com.lagradost.cloudstream3.mapper

/** What the user watched last for one title; drives Continue Watching and Resume. */
@JsonIgnoreProperties(ignoreUnknown = true)
data class WatchEntry(
    val apiName: String,
    val url: String,
    val name: String,
    val posterUrl: String?,
    val episodeData: String,
    val episodeLabel: String?,
    val position: Double,
    val duration: Double,
    val updatedAt: Long,
    /** The title's wide artwork, for Home's backdrop. */
    val backdropUrl: String? = null,
) {
    val progress: Double get() = if (duration > 0) (position / duration).coerceIn(0.0, 1.0) else 0.0
    val finished: Boolean get() = progress >= Library.WATCHED_AT
}

@JsonIgnoreProperties(ignoreUnknown = true)
data class Bookmark(
    val apiName: String,
    val url: String,
    val name: String,
    val posterUrl: String?,
    val type: String?,
    val addedAt: Long,
)

@JsonIgnoreProperties(ignoreUnknown = true)
data class Progress(val position: Double, val duration: Double)

/**
 * History, per-episode progress and bookmarks (My list), persisted as JSON. Each profile has its own; every call
 * about an extension's title uses the profile that extension is set to ([Profiles.activeFor]).
 */
object Library {
    private fun prefs(apiName: String) = store(Profiles.activeFor(apiName).id)
    private fun store(profileId: String) = App.context.getSharedPreferences(Profiles.file("library", profileId), 0)

    private val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()

    init { Profiles.onChange { notifyChanged() } }

    /** Returns a function that unregisters the listener. */
    fun onChange(listener: () -> Unit): () -> Unit {
        listeners += listener
        return { listeners -= listener }
    }

    private inline fun <reified T> read(p: android.content.SharedPreferences, key: String, default: T): T =
        p.getString(key, null)?.let { runCatching { mapper.readValue<T>(it) }.getOrNull() } ?: default

    private fun write(p: android.content.SharedPreferences, key: String, value: Any) {
        p.edit().putString(key, mapper.writeValueAsString(value)).apply()
        listeners.forEach { it() }
    }

    private fun historyIn(p: android.content.SharedPreferences): List<WatchEntry> =
        read<List<WatchEntry>>(p, "history", emptyList()).sortedByDescending { it.updatedAt }

    /** What was watched in [apiName] (its current profile). */
    fun history(apiName: String): List<WatchEntry> = historyIn(prefs(apiName)).filter { it.apiName == apiName }

    /**
     * From here an episode or film counts as watched (its tick, gone from Continue watching).
     * Playing it again still starts where you stopped (up to 92%, see the player).
     */
    const val WATCHED_AT = 0.8

    /**
     * Continue watching for Home: from every extension, each with the profile it is set to, most recent first.
     */
    fun continueWatching(): List<WatchEntry> = Profiles.all().flatMap { profile ->
        historyIn(store(profile.id)).filter { Profiles.activeFor(it.apiName).id == profile.id }
    }.filter { it.progress >= 0.02 && it.progress < WATCHED_AT }.sortedByDescending { it.updatedAt }

    /** Continue watching inside one extension. */
    fun continueWatching(apiName: String): List<WatchEntry> = history(apiName).filter { it.progress >= 0.02 && it.progress < WATCHED_AT }

    fun lastWatched(apiName: String, url: String): WatchEntry? = history(apiName).find { it.url == url }

    fun progress(apiName: String, episodeData: String): Progress? =
        read<Map<String, Progress>>(prefs(apiName), "progress", emptyMap())["$apiName|$episodeData"]

    @Synchronized
    fun record(entry: WatchEntry) {
        val p = prefs(entry.apiName)
        write(p, "history", (listOf(entry) + historyIn(p).filterNot { it.apiName == entry.apiName && it.url == entry.url }).take(500))
        val progress = read<Map<String, Progress>>(p, "progress", emptyMap()).toMutableMap()
        progress["${entry.apiName}|${entry.episodeData}"] = Progress(entry.position, entry.duration)
        write(p, "progress", progress)
    }

    @Synchronized
    fun removeHistory(apiName: String, url: String) {
        val p = prefs(apiName)
        write(p, "history", historyIn(p).filterNot { it.apiName == apiName && it.url == url })
    }

    /** Marks episodes (or a film) as watched; the title's history entry points at the last one. */
    @Synchronized
    fun markWatched(apiName: String, url: String, name: String, posterUrl: String?, episodes: List<Pair<String, String?>>) {
        if (episodes.isEmpty()) return
        val p = prefs(apiName)
        val progress = read<Map<String, Progress>>(p, "progress", emptyMap()).toMutableMap()
        episodes.forEach { (data, _) ->
            val d = progress["$apiName|$data"]?.duration?.takeIf { it > 0 } ?: 1.0
            progress["$apiName|$data"] = Progress(d, d)
        }
        val (lastData, lastLabel) = episodes.last()
        val d = progress["$apiName|$lastData"]!!.duration
        val entry = WatchEntry(apiName, url, name, posterUrl, lastData, lastLabel, d, d, System.currentTimeMillis())
        p.edit()
            .putString("progress", mapper.writeValueAsString(progress))
            .putString("history", mapper.writeValueAsString((listOf(entry) + historyIn(p).filterNot { it.apiName == apiName && it.url == url }).take(500)))
            .apply()
        listeners.forEach { it() }
    }

    /** The opposite of [markWatched]: forgets the progress of those episodes and the history entry. */
    @Synchronized
    fun markUnwatched(apiName: String, url: String, episodes: List<String>) {
        val p = prefs(apiName)
        val progress = read<Map<String, Progress>>(p, "progress", emptyMap()).toMutableMap()
        episodes.forEach { progress.remove("$apiName|$it") }
        p.edit()
            .putString("progress", mapper.writeValueAsString(progress))
            .putString("history", mapper.writeValueAsString(historyIn(p).filterNot { it.apiName == apiName && it.url == url }))
            .apply()
        listeners.forEach { it() }
    }

    /** Tells the screens to redraw. */
    fun notifyChanged() = listeners.forEach { it() }

    fun isWatched(apiName: String, episodeData: String) =
        progress(apiName, episodeData)?.let { it.duration > 0 && it.position / it.duration >= WATCHED_AT } == true

    /** My list of [apiName] (its current profile), newest first. */
    fun bookmarks(apiName: String): List<Bookmark> =
        read<List<Bookmark>>(prefs(apiName), "bookmarks", emptyList()).filter { it.apiName == apiName }.sortedByDescending { it.addedAt }

    fun isBookmarked(apiName: String, url: String) = bookmarks(apiName).any { it.url == url }

    /** Returns true if the title is now in My list. */
    @Synchronized
    fun toggleBookmark(b: Bookmark): Boolean {
        val p = prefs(b.apiName)
        val current = read<List<Bookmark>>(p, "bookmarks", emptyList())
        val exists = current.any { it.apiName == b.apiName && it.url == b.url }
        write(p, "bookmarks", if (exists) current.filterNot { it.apiName == b.apiName && it.url == b.url } else listOf(b) + current)
        return !exists
    }

    /** Marks the episode a Continue watching entry is on as watched (it leaves Continue watching). */
    fun markWatched(e: WatchEntry) = markWatched(e.apiName, e.url, e.name, e.posterUrl, listOf(e.episodeData to e.episodeLabel))

    /** Forgets everything watched in [apiName] (its current profile). */
    @Synchronized
    fun clearHistory(apiName: String) {
        val p = prefs(apiName)
        write(p, "history", historyIn(p).filterNot { it.apiName == apiName })
    }

    // ---- hidden titles (hold OK on a poster → Hide this title; Settings → Hidden titles brings them back)

    @Volatile private var hiddenCache: Map<String, Set<String>>? = null
    init { listeners += { hiddenCache = null } }

    /** Hidden titles of [apiName] (its current profile), newest first. */
    fun hidden(apiName: String): List<Bookmark> =
        read<List<Bookmark>>(prefs(apiName), "hidden", emptyList()).filter { it.apiName == apiName }.sortedByDescending { it.addedAt }

    /** Every hidden title of every profile: (profile, title). */
    fun allHidden(): List<Pair<Profiles.Profile, Bookmark>> = Profiles.all().flatMap { p ->
        read<List<Bookmark>>(store(p.id), "hidden", emptyList()).map { p to it }
    }

    /** Asked by every poster as it is drawn, so it is answered from memory (cleared on any library or profile change). */
    fun isHidden(apiName: String, url: String): Boolean {
        val cache = hiddenCache ?: java.util.concurrent.ConcurrentHashMap<String, Set<String>>().also { hiddenCache = it }
        val set = cache[apiName] ?: hidden(apiName).map { it.url }.toSet().also { (cache as? MutableMap)?.put(apiName, it) }
        return url in set
    }

    @Synchronized
    fun hide(b: Bookmark) {
        val p = prefs(b.apiName)
        val list = read<List<Bookmark>>(p, "hidden", emptyList())
        if (list.none { it.apiName == b.apiName && it.url == b.url }) write(p, "hidden", listOf(b) + list)
    }

    /** Shows a hidden title again (in the profile it was hidden in). */
    @Synchronized
    fun unhide(profileId: String, apiName: String, url: String) {
        val p = store(profileId)
        write(p, "hidden", read<List<Bookmark>>(p, "hidden", emptyList()).filterNot { it.apiName == apiName && it.url == url })
    }
}
