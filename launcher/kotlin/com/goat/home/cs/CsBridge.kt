package com.goat.home.cs

import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** What the launcher's home screen (Java) reads from the CloudStream side. */
object CsBridge {
    /** One extension (a provider) on Home's "Streaming services" row. */
    class Tile(@JvmField val apiName: String, @JvmField val iconUrl: String?, @JvmField val language: String?, @JvmField val types: String)

    /** Every loaded extension, by name. */
    @JvmStatic fun tiles(): List<Tile> {
        val icons = PluginManager.loaded.values.associate { it.instance.filename to it.data.iconUrl }
        return Engine.providers().map { api ->
            Tile(api.name, icons[api.sourcePlugin]?.replace("%size%", "128"), api.lang.takeIf { it.isNotBlank() && it != "un" },
                api.supportedTypes.take(3).joinToString(" · ") { it.name.replace(Regex("([a-z])([A-Z])"), "$1 $2") })
        }
    }

    /** Continue watching, most recent first (titles started and not finished, from every extension). */
    @JvmStatic fun continueWatching(): List<WatchEntry> = Library.continueWatching().take(12)

    @JvmStatic fun extensionsSummary(): String {
        val n = PluginManager.installed().size
        val repos = RepositoryManager.getRepositories().size
        return if (n == 0 && repos == 0) "None yet · add a repository" else "$n installed · $repos repositories"
    }

    /**
     * Settings → Add repository or extension: a repository's code or link (cloudstreamrepo:// too), or one
     * extension's .cs3 link, which is installed straight away.
     */
    @JvmStatic fun addRepositoryOrExtension(input: String) {
        val text = input.trim()
        if (text.isEmpty()) return
        if (!text.substringBefore('?').endsWith(".cs3", true)) { addRepository(text); return }
        App.scope.launch {
            val name = text.substringBefore('?').substringAfterLast('/').removeSuffix(".cs3").ifBlank { "Extension" }
            val ok = PluginManager.installFile(text, null, name, RepositoryManager.pluginPath(name, "direct-links", "cs3"), null, load = true)
            App.toast(if (ok) "Installed $name: it's on Home under Streaming services" else "Couldn't install that extension link")
            PluginManager.bumpVersion()
        }
    }

    /** Settings → Update all extensions. */
    @JvmStatic fun updateAll() {
        App.toast("Checking for extension updates…")
        App.scope.launch {
            val updated = runCatching { PluginManager.updateAll() }.getOrDefault(emptyList())
            App.toast(if (updated.isEmpty()) "Every extension is up to date" else "Updated ${updated.joinToString()}")
            PluginManager.bumpVersion()
        }
    }

    /** From the Windows installer: adds a CloudStream repository (code or link) in the background. */
    @JvmStatic fun addRepository(input: String) {
        App.scope.launch {
            runCatching { RepositoryManager.addRepository(input) }
                .onSuccess { App.toast("Added ${it.name}: install its extensions in Settings → Extensions"); PluginManager.bumpVersion() }
                .onFailure { App.toast("Couldn't add the repository: ${it.message}") }
        }
    }

    /** From the Windows installer: adds an M3U playlist to Live TV. */
    @JvmStatic fun addPlaylist(url: String) {
        App.scope.launch {
            runCatching { LiveTv.add(LiveTv.Kind.M3U, url) }
                .onSuccess { (s, n) -> App.toast("Live TV: added ${s.name} ($n channels)") }
                .onFailure { App.toast("Couldn't add the playlist: ${it.message}") }
        }
    }

    @JvmStatic fun liveSummary(): String {
        val s = LiveTv.saved()
        return if (s.isEmpty()) "No sources" else "${s.count { it.enabled }} of ${s.size} sources on"
    }

    fun interface OnArt { fun done(url: String?) }

    /** A banner picked from each extension's catalogue (kept for 15 minutes, then another one). */
    private val arts = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, String>>()

    /**
     * A wide picture for extension [apiName]'s Home banner: the backdrop of a random title from its first catalogue
     * row. [done] runs on any thread (null when there's none).
     */
    @JvmStatic fun bannerArt(apiName: String, done: OnArt) {
        arts[apiName]?.takeIf { System.currentTimeMillis() - it.first < 15 * 60_000L }?.let { done.done(it.second); return }
        App.scope.launch {
            val url = runCatching {
                val api = Engine.provider(apiName) ?: return@runCatching null
                val section = Catalogs.enabled(api).firstOrNull()?.section ?: return@runCatching null
                val items = Engine.homePage(api, section, 1)?.items?.flatMap { it.list }.orEmpty().take(12)
                val pick = items.randomOrNull() ?: return@runCatching null
                val details = runCatching { Titles.load(api, pick.url) }.getOrNull()
                details?.backgroundPosterUrl ?: details?.posterUrl ?: pick.posterUrl
            }.getOrNull()
            if (url != null) arts[apiName] = System.currentTimeMillis() to url
            done.done(url)
        }
    }

    private val logoPrefs get() = App.context.getSharedPreferences("cs_web_logos", 0)

    /** A name as compared with page titles: letters and digits only, without "provider". */
    private fun norm(s: String) = s.lowercase().replace("provider", "").replace(Regex("[^a-z0-9]"), "")

    /**
     * The logo of the service or studio an extension is named after ("Disney+ Hotstar", "Pixar", "Star Wars"), from
     * Wikipedia (its page picture, as a PNG). Only a page whose title matches the name counts, so extensions with
     * made-up names get none. Found logos are remembered; a name with none is asked again after a week.
     * [done] runs on any thread (null when there's none).
     */
    @JvmStatic fun webLogo(name: String, done: OnArt) {
        val key = norm(name)
        if (key.length < 2) { done.done(null); return }
        logoPrefs.getString(key, null)?.let { saved ->
            val (at, url) = saved.substringBefore('|').toLongOrNull() to saved.substringAfter('|')
            if (url.isNotEmpty()) { done.done(url); return }
            if (at != null && System.currentTimeMillis() - at < 7 * 24 * 3600_000L) { done.done(null); return }
        }
        App.scope.launch {
            val url = runCatching { wikipediaLogo(name) }.onFailure { android.util.Log.w("weblogo", "$name: $it") }.getOrNull()
            if (url != null || App.online()) logoPrefs.edit().putString(key, "${System.currentTimeMillis()}|${url.orEmpty()}").apply()
            done.done(url)
        }
    }

    private suspend fun wikipediaLogo(name: String): String? {
        val api = "https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&prop=pageimages&piprop=thumbnail&pithumbsize=800"
        val headers = mapOf("User-Agent" to "GoatHomeApp/0.1 (Android TV launcher)")
        val clean = name.replace(Regex("(?i)provider"), "").trim()
        fun pages(json: String) = org.json.JSONObject(json).optJSONObject("query")?.optJSONArray("pages")
        fun pick(arr: org.json.JSONArray?, exact: Boolean = false): String? {
            arr ?: return null
            val want = norm(clean)
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                val title = norm(p.optString("title").substringBefore(" ("))
                val src = p.optJSONObject("thumbnail")?.optString("source")?.ifBlank { null } ?: continue
                // The page asked for by name (renamed services redirect, e.g. Disney+ Hotstar → JioHotstar) always counts.
                if (exact || title == want || (want.length >= 4 && (title.startsWith(want) || want.startsWith(title) && title.length >= 4))) return src
            }
            return null
        }
        val title = java.net.URLEncoder.encode(clean, "UTF-8")
        pick(pages(com.lagradost.cloudstream3.app.get("$api&redirects=1&titles=$title", headers = headers).text), exact = true)?.let { return it }
        val search = java.net.URLEncoder.encode("$clean streaming", "UTF-8")
        return pick(pages(com.lagradost.cloudstream3.app.get("$api&generator=search&gsrlimit=5&gsrsearch=$search", headers = headers).text))
    }

    @JvmStatic fun hiddenCount(): Int = Library.allHidden().size

    /** Home's Continue watching: hold OK → remove it / mark it as watched. */
    @JvmStatic fun removeFromContinue(e: WatchEntry) = Library.removeHistory(e.apiName, e.url)
    @JvmStatic fun markWatched(e: WatchEntry) = Library.markWatched(e)

    /** True while installed extensions are still loading (just after start). */
    @JvmStatic fun loading(): Boolean = !PluginManager.ready.value

    /**
     * Calls [r] on the main thread whenever extensions or Continue watching change. Returns what stops it.
     */
    @JvmStatic fun listen(r: Runnable): Runnable {
        val main = Handler(Looper.getMainLooper())
        val post = Runnable { main.removeCallbacks(r); main.postDelayed(r, 150) }
        val offLibrary = Library.onChange { post.run() }
        var first = true
        val job: Job = App.scope.launch {
            PluginManager.version.collect { if (first) first = false else post.run() }
        }
        return Runnable { offLibrary(); job.cancel(); main.removeCallbacks(r) }
    }
}
