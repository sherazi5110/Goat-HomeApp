package com.horizon.home.cs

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
