package com.goat.home

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import com.goat.home.cs.App
import com.goat.home.cs.Backup
import com.goat.home.cs.CsActivity
import com.goat.home.cs.CsBridge
import com.goat.home.cs.LiveTv
import com.goat.home.cs.PluginManager
import com.goat.home.cs.PluginWrapper
import com.goat.home.cs.RepositoryManager
import com.goat.home.cs.Settings
import com.goat.home.cs.Updates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * The CloudStream and Live TV pages of Goat Home's settings panel, in the panel's own rows and toggles:
 * Extensions (and one page per repository), Live TV, and Updates and backup.
 */
object SettingsPages {
    private const val PICK_CS3 = 41
    private const val PICK_M3U = 42
    private const val PICK_BACKUP = 43

    /** A repository's extensions once read (null while reading). */
    private val repoPlugins = HashMap<String, List<PluginWrapper>?>()
    /** Extensions being installed right now. */
    private val busy = HashSet<String>()
    /** The country picked under "Free channels by country". */
    private var freeCountry: String? = null

    fun parent(page: String): String = if (page.startsWith("repo:")) "extensions" else "main"

    fun build(a: SettingsActivity, page: String) {
        a.list.removeAllViews()
        a.refreshers.clear()
        when {
            page == "extensions" -> extensions(a)
            page.startsWith("repo:") -> repository(a, page.removePrefix("repo:"))
            page == "livetv" -> liveTv(a)
            page == "backup" -> backup(a)
            page == "buttons" -> buttons(a)
            page == "hidden" -> hidden(a)
            page == "logs" -> logs(a)
            else -> a.go("main")
        }
    }

    // ------------------------------------------------------------------ helpers

    /** Work off the screen; [done] runs on the screen afterwards, then the page redraws. */
    private fun work(a: SettingsActivity, block: suspend () -> String?) {
        App.scope.launch {
            val message = runCatching { block() }.getOrElse { it.message ?: it.toString() }
            withContext(Dispatchers.Main) {
                message?.let { App.toast(it) }
                if (!a.isFinishing) a.redraw()
            }
        }
    }

    private fun dialog(a: Activity) = AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)

    private fun field(a: Activity, hint: String, value: String = "", password: Boolean = false) = EditText(a).apply {
        setHint(hint)
        setText(value)
        setSingleLine(true)
        inputType = if (password) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
    }

    /** A dialog with text fields; [onOk] gets their texts. */
    private fun ask(a: Activity, title: String, message: String?, fields: List<EditText>, ok: String, onOk: (List<String>) -> Unit) {
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(U.s(20f), U.s(6f), U.s(20f), 0)
            fields.forEach { addView(it) }
        }
        dialog(a).setTitle(title).apply { message?.let { setMessage(it) } }.setView(box)
            .setPositiveButton(ok) { _, _ -> onOk(fields.map { it.text.toString().trim() }) }
            .setNegativeButton("Cancel", null).show().also { U.freshOk(it) }
    }

    private fun confirm(a: Activity, title: String, message: String?, yes: String, onYes: () -> Unit) {
        dialog(a).setTitle(title).apply { message?.let { setMessage(it) } }
            .setPositiveButton(yes) { _, _ -> onYes() }.setNegativeButton("Cancel", null).show().also { U.freshOk(it) }
    }

    private fun choose(a: Activity, title: String, items: List<String>, onPick: (Int) -> Unit) {
        dialog(a).setTitle(title).setItems(items.toTypedArray()) { _, i -> onPick(i) }.show().also { U.freshOk(it) }
    }

    /** Android's file picker; some TVs have none. */
    private fun pick(a: Activity, request: Int, vararg types: String) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            .putExtra(Intent.EXTRA_MIME_TYPES, types)
        runCatching { a.startActivityForResult(i, request) }.onFailure {
            runCatching { a.startActivityForResult(Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), request) }
                .onFailure { App.toast("This device has no file picker") }
        }
    }

    private fun fileName(a: Activity, uri: Uri): String = runCatching {
        a.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "file"

    fun onResult(a: SettingsActivity, request: Int, result: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (result != Activity.RESULT_OK) return
        when (request) {
            PICK_CS3 -> work(a) {
                val name = fileName(a, uri).let { if (it.endsWith(".cs3")) it else "$it.cs3" }
                val r = withContext(Dispatchers.IO) { a.contentResolver.openInputStream(uri)!!.use { PluginManager.sideload(name, it) } }
                PluginManager.bumpVersion()
                r.fold({ "Installed ${it.manifest.name ?: name}" }, { "Couldn't install: ${it.message}" })
            }
            PICK_M3U -> work(a) {
                val name = fileName(a, uri)
                val file = withContext(Dispatchers.IO) {
                    val dir = File(a.filesDir, "playlists").apply { mkdirs() }
                    File(dir, name.replace(Regex("[^A-Za-z0-9._-]"), "_")).also { f ->
                        a.contentResolver.openInputStream(uri)!!.use { input -> f.outputStream().use { input.copyTo(it) } }
                    }
                }
                val (s, n) = LiveTv.add(LiveTv.Kind.M3U, file.toURI().toString(), name.substringBeforeLast('.'))
                "Added ${s.name}: $n channels"
            }
            PICK_BACKUP -> restore(a, uri)
        }
    }

    // ------------------------------------------------------------------ Extensions

    private fun extensions(a: SettingsActivity) {
        a.header("Extensions", "CloudStream extensions show on Home under Streaming services and open like apps. " +
            "Add a repository with its code or link, then install its extensions.")

        a.section("ADD")
        a.item("Add repository", "A shortcode, a repo.json link or a cloudstreamrepo:// link. An extension's .cs3 link installs that one extension.", null, {
            ask(a, "Add repository", null, listOf(field(a, "Code or link")), "Add") { (text) ->
                if (text.isEmpty()) return@ask
                if (text.substringBefore('?').endsWith(".cs3", true)) { CsBridge.addRepositoryOrExtension(text); return@ask }
                work(a) {
                    val r = RepositoryManager.addRepository(text)
                    repoPlugins.remove(r.url)
                    PluginManager.bumpVersion()
                    withContext(Dispatchers.Main) { a.go("repo:" + r.url) }
                    "Added ${r.name}: choose its extensions"
                }
            }
        }, null)
        a.item("From file", "Install a .cs3 extension file saved on this device", null, { pick(a, PICK_CS3, "application/octet-stream", "application/zip", "*/*") }, null)
        a.item("Update all", "Install newer versions from their repositories", null, {
            App.toast("Checking for updates…")
            work(a) {
                val updated = PluginManager.updateAll()
                PluginManager.bumpVersion()
                if (updated.isEmpty()) "Every extension is up to date" else "Updated ${updated.joinToString()}"
            }
        }, null)
        a.switchItem("Update extensions automatically", "Shortly after the projector starts",
            { Settings.autoUpdateExtensions }, { Settings.autoUpdateExtensions = it }, null)

        a.section("REPOSITORIES")
        val repos = RepositoryManager.getRepositories()
        if (repos.isEmpty()) a.note("No repositories yet. Add one above.")
        repos.forEach { r ->
            a.item(r.name, (r.description ?: r.url) + " · hold OK to remove", { "›" }, { a.go("repo:" + r.url) }, {
                confirm(a, "Remove ${r.name}?", "Its extensions are uninstalled too.", "Remove") {
                    RepositoryManager.removeRepository(r.url); repoPlugins.remove(r.url); PluginManager.bumpVersion(); a.redraw()
                }
            })
        }

        val installed = PluginManager.installed().sortedBy { (it.name ?: it.internalName).lowercase() }
        a.section("INSTALLED · ${installed.size}")
        if (installed.isEmpty()) a.note("Nothing installed yet.")
        installed.forEach { data ->
            val failure = PluginManager.failures[data.internalName]
            val loaded = PluginManager.loaded.values.firstOrNull { it.data.internalName == data.internalName }
            val providers = loaded?.providers.orEmpty()
            val detail = when {
                failure != null -> "Didn't load: ${failure.message ?: failure}"
                loaded != null -> listOfNotNull("v${loaded.data.version}", providers.joinToString { it.name }.ifBlank { null }).joinToString(" · ")
                else -> "Loading…"
            }
            val settings = (loaded?.instance as? com.lagradost.cloudstream3.plugins.Plugin)?.openSettings
            a.item(data.name ?: data.internalName, detail, { "›" }, {
                val options = buildList {
                    providers.forEach { p -> add("Open ${p.name}" to { CsActivity.openExtension(a, p.name) }) }
                    if (settings != null) add("Its settings" to { CsActivity.openPluginSettings(a, data.internalName) })
                    if (failure != null || data.isOnline) add("Reinstall" to {
                        work(a) {
                            val r = PluginManager.reinstall(data.internalName)
                            PluginManager.bumpVersion()
                            r.fold({ "${data.name ?: data.internalName} reinstalled" }, { "Couldn't reinstall: ${it.message}" })
                        }
                    })
                    add("Uninstall" to {
                        confirm(a, "Uninstall ${data.name ?: data.internalName}?", null, "Uninstall") {
                            PluginManager.uninstall(data.internalName); PluginManager.bumpVersion(); a.redraw()
                        }
                    })
                }
                choose(a, data.name ?: data.internalName, options.map { it.first }) { options[it].second() }
            }, null)
        }

        a.section("PLAYER")
        a.switchItem("Start the best source by itself", "Off: the list of sources opens and you choose",
            { Settings.autoPlay }, { Settings.autoPlay = it }, null)
        a.switchItem("Prepare sources on the title page", "Starts looking for sources while you read about a title, so Play starts sooner",
            { Settings.prepareSources }, { Settings.prepareSources = it }, null)
        val waits = listOf(20, 40, 60, 90)
        a.item("Look for sources for", "How long an extension may search before the best source found starts",
            { "${Settings.sourcesTimeoutSeconds} seconds" }, {
                Settings.sourcesTimeoutSeconds = waits[(waits.indexOf(Settings.sourcesTimeoutSeconds) + 1) % waits.size]
            }, null)
        val qualities = listOf(0 to "Best available", 2160 to "4K", 1080 to "1080p", 720 to "720p")
        a.item("Preferred quality", null, { qualities.firstOrNull { it.first == Settings.preferredQuality }?.second ?: "Best available" }, {
            val i = qualities.indexOfFirst { it.first == Settings.preferredQuality }
            Settings.preferredQuality = qualities[(i + 1) % qualities.size].first
        }, null)
        a.item("Preferred audio languages", "Sources whose names say these languages come first", { Settings.audioLanguage.ifEmpty { "Any" } }, {
            ask(a, "Languages first", null, listOf(field(a, "e.g. English, Hindi", Settings.audioLanguage)), "Save") { (t) ->
                Settings.audioLanguage = t; a.redraw()
            }
        }, null)
        a.switchItem("Play the next episode by itself", "A 10-second countdown near the end; Back cancels it",
            { Settings.autoPlayNext }, { Settings.autoPlayNext = it }, null)
        a.item("Subtitle languages", "Subtitles in these languages turn on by themselves (e.g. English, en)", { Settings.subtitleLanguage.ifEmpty { "Off" } }, {
            ask(a, "Subtitle languages", null, listOf(field(a, "e.g. English, Hindi", Settings.subtitleLanguage)), "Save") { (t) ->
                Settings.subtitleLanguage = t; a.redraw()
            }
        }, null)
        fun <T> cycle(list: List<Pair<T, String>>, now: T): T = list[(list.indexOfFirst { it.first == now } + 1) % list.size].first
        fun <T> label(list: List<Pair<T, String>>, now: T) = list.firstOrNull { it.first == now }?.second ?: list.first().second
        val zooms = listOf("FIT" to "Fit", "FILL" to "Fill", "STRETCH" to "Stretch")
        a.item("Zoom", "How the picture fills the screen (also on the player's Zoom button)", { label(zooms, Settings.playerZoom) },
            { Settings.playerZoom = cycle(zooms, Settings.playerZoom) }, null)
        val boosts = listOf(100 to "Normal", 125 to "125%", 150 to "150%", 175 to "175%", 200 to "200%")
        a.item("Volume boost", "Louder than the device's maximum, for quiet streams", { label(boosts, Settings.volumeBoost) },
            { Settings.volumeBoost = cycle(boosts, Settings.volumeBoost) }, null)

        a.switchItem("Skip intro buttons (anime)", "Intro, recap and credits times from AniSkip", { Settings.skipButtons }, { Settings.skipButtons = it }, null)
        a.switchItem("Skip intros automatically (anime)", null, { Settings.autoSkip }, { Settings.autoSkip = it }, null)

        a.section("BUFFERING")
        val aheads = listOf(30 to "30 seconds", 60 to "1 minute", 120 to "2 minutes", 300 to "5 minutes")
        a.item("Load ahead", "More is smoother on a slow connection but uses more memory", { label(aheads, Settings.bufferAheadSec) },
            { Settings.bufferAheadSec = cycle(aheads, Settings.bufferAheadSec) }, null)
        val mems = listOf(0 to "Automatic", 64 to "64 MB", 128 to "128 MB", 256 to "256 MB")
        a.item("Buffer memory", null, { label(mems, Settings.bufferMemoryMb) }, { Settings.bufferMemoryMb = cycle(mems, Settings.bufferMemoryMb) }, null)
        val starts = listOf(1000 to "1 second", 1500 to "1.5 seconds", 3000 to "3 seconds", 5000 to "5 seconds")
        a.item("Start after", "How much is loaded before the picture starts", { label(starts, Settings.startBufferMs) },
            { Settings.startBufferMs = cycle(starts, Settings.startBufferMs) }, null)

        a.section("SUBTITLE STYLE")
        val st = com.goat.home.cs.player.SubtitleStyle
        a.item("Size", null, { st.label(st.sizes, Settings.subtitleSize) }, { Settings.subtitleSize = cycle(st.sizes, Settings.subtitleSize) }, null)
        a.item("Colour", null, { st.label(st.colors, Settings.subtitleColor) }, { Settings.subtitleColor = cycle(st.colors, Settings.subtitleColor) }, null)
        a.item("Font", null, { st.label(st.fonts, Settings.subtitleFont) }, { Settings.subtitleFont = cycle(st.fonts, Settings.subtitleFont) }, null)
        a.switchItem("Bold", null, { Settings.subtitleBold }, { Settings.subtitleBold = it }, null)
        a.item("Edge", null, { st.label(st.edges, Settings.subtitleEdge) }, { Settings.subtitleEdge = cycle(st.edges, Settings.subtitleEdge) }, null)
        a.switchItem("Background box", null, { Settings.subtitleBackground }, { Settings.subtitleBackground = it }, null)
        a.item("Background darkness", null, { label(st.opacities, Settings.subtitleBackgroundOpacity) },
            { Settings.subtitleBackgroundOpacity = cycle(st.opacities, Settings.subtitleBackgroundOpacity) }, null)
        a.item("Position", null, { label(st.heights, Settings.subtitleHeight) }, { Settings.subtitleHeight = cycle(st.heights, Settings.subtitleHeight) }, null)
        a.switchItem("Italic", "Slanted letters (subtitle files)", { Settings.subtitleItalic }, { Settings.subtitleItalic = it }, null)
        a.switchItem("All capitals", "SHOUTY BUT EASY TO READ (subtitle files)", { Settings.subtitleUppercase }, { Settings.subtitleUppercase = it }, null)
        a.switchItem("Remove closed captions", "Hides [door knocks], (laughs), ♪ lyrics and NAME: labels", { Settings.subtitleNoCaptions }, { Settings.subtitleNoCaptions = it }, null)
        a.switchItem("Remove ads", "Hides \"Subtitles by…\" and website lines", { Settings.subtitleNoAds }, { Settings.subtitleNoAds = it }, null)
    }

    private fun repository(a: SettingsActivity, url: String) {
        val repo = RepositoryManager.getRepositories().firstOrNull { it.url == url } ?: run { a.go("extensions"); return }
        a.header(repo.name, repo.description ?: repo.url)
        if (!repoPlugins.containsKey(url)) {
            repoPlugins[url] = null
            App.scope.launch {
                val list = runCatching { RepositoryManager.getRepoPlugins(repo) }.getOrNull()
                repoPlugins[url] = list ?: emptyList()
                if (list == null) App.toast("Couldn't read ${repo.name}")
                withContext(Dispatchers.Main) { if (a.page == "repo:$url" && !a.isFinishing) a.redraw() }
            }
        }
        val plugins = repoPlugins[url]
        if (plugins == null) { a.note("Reading the repository…"); return }
        val installed = PluginManager.installed().associateBy { it.internalName }

        fun install(w: PluginWrapper) {
            busy += w.plugin.internalName
            work(a) {
                val r = PluginManager.install(w)
                busy -= w.plugin.internalName
                PluginManager.bumpVersion()
                r.fold({ "Installed ${w.plugin.name}" }, { "Couldn't install ${w.plugin.name}: ${it.message}" })
            }
        }

        a.section("EXTENSIONS · ${plugins.size}")
        val missing = plugins.filter { it.plugin.internalName !in installed && it.plugin.status != 0 }
        if (missing.size > 1) a.item("Install all", "${missing.size} extensions not installed yet", null, {
            App.toast("Installing ${missing.size} extensions…")
            missing.forEach { busy += it.plugin.internalName }
            work(a) {
                var ok = 0
                missing.forEach { w -> if (PluginManager.install(w).isSuccess) ok++; busy -= w.plugin.internalName }
                PluginManager.bumpVersion()
                "Installed $ok of ${missing.size}"
            }
        }, null)
        plugins.sortedBy { it.plugin.name.lowercase() }.forEach { w ->
            val p = w.plugin
            val have = installed[p.internalName]
            val detail = listOfNotNull(p.language?.uppercase(), p.tvTypes?.takeIf { it.isNotEmpty() }?.joinToString(), "v${p.version}",
                when (p.status) { 0 -> "Down"; 2 -> "Slow"; 3 -> "Beta"; else -> null }, p.description).joinToString(" · ")
            val state = when {
                p.internalName in busy -> "Installing…"
                have == null -> "Install"
                p.version > have.version -> "Update"
                else -> "Installed ✓"
            }
            a.item(p.name, detail, { state }, {
                when {
                    p.internalName in busy -> {}
                    have == null || p.version > have.version -> install(w)
                    else -> confirm(a, "Uninstall ${p.name}?", null, "Uninstall") {
                        PluginManager.uninstall(p.internalName); PluginManager.bumpVersion(); a.redraw()
                    }
                }
            }, null)
        }

        a.section("REPOSITORY")
        a.item("Reload", "Read the repository's list again", null, { repoPlugins.remove(url); a.redraw() }, null)
        a.item("Remove this repository", "Its extensions are uninstalled too", null, {
            confirm(a, "Remove ${repo.name}?", null, "Remove") {
                RepositoryManager.removeRepository(url); repoPlugins.remove(url); PluginManager.bumpVersion(); a.go("extensions")
            }
        }, null)
    }

    // ------------------------------------------------------------------ Live TV

    private fun countries(): List<Pair<String, String>> = Locale.getISOCountries()
        .map { it to LiveTv.countryName(it) }.sortedBy { it.second }

    private fun liveTv(a: SettingsActivity) {
        a.header("Live TV", "Channels from M3U playlists and Xtream Codes logins, with their TV guide.")
        a.item("Open Live TV", null, null, { CsActivity.openLive(a) }, null)

        a.section("YOUR SOURCES")
        val sources = LiveTv.saved()
        if (sources.isEmpty()) a.note("No sources. Add a playlist below.")
        sources.forEach { s ->
            a.switchItem(s.name, "${s.kind.label} · ${s.url} · hold OK to remove", { LiveTv.saved().firstOrNull { it.id == s.id }?.enabled == true },
                { LiveTv.setEnabled(s.id, it) }, {
                    confirm(a, "Remove ${s.name}?", null, "Remove") { LiveTv.remove(s.id); a.redraw() }
                })
        }

        a.section("ADD A SOURCE")
        a.item("M3U playlist", "A playlist address, with an optional name and TV guide (XMLTV) address", null, {
            ask(a, "M3U playlist", null, listOf(field(a, "Playlist address (.m3u)"), field(a, "Name (optional)"), field(a, "XMLTV guide address (optional)")), "Add") { (url, name, epg) ->
                if (url.isEmpty()) return@ask
                App.toast("Reading the playlist…")
                work(a) { val (s, n) = LiveTv.add(LiveTv.Kind.M3U, url, name, epg); "Added ${s.name}: $n channels" }
            }
        }, null)
        a.item("Xtream Codes", "Your service's server address, username and password", null, {
            ask(a, "Xtream Codes", null, listOf(field(a, "Server address (http://host:port)"), field(a, "Username"),
                field(a, "Password", password = true), field(a, "Name (optional)")), "Add") { (url, user, pass, name) ->
                if (url.isEmpty()) return@ask
                App.toast("Signing in…")
                work(a) { val (s, n) = LiveTv.add(LiveTv.Kind.XTREAM, url, name, null, user, pass); "Added ${s.name}: $n channels" }
            }
        }, null)
        a.item("Choose a playlist file", "A .m3u or .m3u8 file saved on this device", null, {
            pick(a, PICK_M3U, "audio/x-mpegurl", "application/x-mpegurl", "application/vnd.apple.mpegurl", "*/*")
        }, null)

        a.section("FREE CHANNELS BY COUNTRY")
        a.note("From iptv-org, the open list of publicly available channels. Region-locked channels from your own country play; " +
            "dead links can be hidden with Check channels on the Live TV page.")
        val country = freeCountry ?: LiveTv.homeCountry
        a.item("Country", null, { LiveTv.countryName(country) }, {
            val list = countries()
            choose(a, "Country", list.map { it.second }) { freeCountry = list[it].first; a.redraw() }
        }, null)
        a.item("Add its channels", null, { LiveTv.countryName(country) }, {
            App.toast("Reading ${LiveTv.countryName(country)}'s channels…")
            work(a) {
                val (s, n) = LiveTv.add(LiveTv.Kind.M3U, LiveTv.iptvOrgCountryUrl(country), "${LiveTv.countryName(country)} (iptv-org)")
                "Added ${s.name}: $n channels"
            }
        }, null)

        a.section("OPTIONS")
        a.switchItem("Check channels automatically", "When Live TV opens, the channels showing are tested in the background (each once a day), and broken links can be hidden",
            { LiveTv.autoCheck }, { LiveTv.autoCheck = it }, null)
        a.switchItem("Hide channels that don't work", "Broken links found by the check, or that failed to play",
            { LiveTv.hideNotWorking }, { LiveTv.hideNotWorking = it }, null)
        a.switchItem("Hide region-locked channels", "Channels marked as playing only in their own country are left out, except ones from your country",
            { LiveTv.hideRegionLocked }, { LiveTv.hideRegionLocked = it }, null)
        a.item("Your country", null, { LiveTv.countryName(LiveTv.homeCountry) }, {
            val list = countries()
            choose(a, "Your country", list.map { it.second }) { LiveTv.homeCountry = list[it].first; a.redraw() }
        }, null)
        a.switchItem("Refresh channel lists daily", "Otherwise they're kept until you refresh them on the Live TV page",
            { LiveTv.refreshDaily }, { LiveTv.refreshDaily = it }, null)
        a.switchItem("Play channels with an expired certificate", "Many public servers let their certificate run out. Tried again accepting it, if it is otherwise genuine. Only for Live TV streams.",
            { LiveTv.allowExpired }, { LiveTv.allowExpired = it }, null)
        a.switchItem("Retry without encryption", "When a playlist channel's https address fails, try the same address over plain http. Never for Xtream logins.",
            { LiveTv.retryPlain }, { LiveTv.retryPlain = it }, null)
        a.switchItem("Show adult channel groups", null, { LiveTv.showAdult }, { LiveTv.showAdult = it }, null)
    }

    // ------------------------------------------------------------------ Logs and reports

    private fun logs(a: SettingsActivity) {
        a.header("Logs and reports", "When something doesn't work, the log shows what Goat Home was doing. Send a report and pass on " +
            "the link it gives you. Passwords, logins, keys and cookies are taken out first.")
        a.item("Show the log", "The app's state, its last crashes and what it did recently", null, { withReport(a) { showText(a, "Goat Home log", it) } }, null)
        a.item("Send a report", "Uploads it and gives you a short link to pass on", null, {
            confirm(a, "Send a report?", "The report (app version, device, helper, extensions and their errors, Live TV source names, " +
                "the last crashes and the recent log, with passwords and keys taken out) is uploaded to paste.rs. Anyone with the " +
                "link can read it.", "Send") {
                withReport(a) { report ->
                    App.toast("Sending…")
                    App.scope.launch {
                        val result = runCatching { Reports.upload(report) }
                        withContext(Dispatchers.Main) {
                            if (a.isFinishing) return@withContext
                            result.onSuccess { url -> showLink(a, url) }.onFailure { App.toast(it.message ?: it.toString()) }
                        }
                    }
                }
            }
        }, null)
        a.item("Save the report to a file", "In the Download folder, to copy it off with a file manager", null, {
            withReport(a) { report ->
                runCatching { Reports.save(a, report) }.onSuccess { App.toast("Saved: $it") }.onFailure { App.toast("Couldn't save it: ${it.message ?: it}") }
            }
        }, null)
        val crashes = listOf("app", "helper").count { Crashes.last(a, it) != null }
        if (crashes > 0) a.item("Forget the crash records", "$crashes saved", null, {
            listOf("app", "helper").forEach { File(a.filesDir, "crash-$it.txt").delete() }
            a.redraw()
        }, null)
        a.note("Tip: do the thing that goes wrong first, then come here straight away, so it's in the recent log.")
    }

    /** Builds the report off the screen (reading the log takes a moment), then hands it over. */
    private fun withReport(a: SettingsActivity, then: (String) -> Unit) {
        App.toast("Reading the log…")
        App.scope.launch {
            val report = runCatching { Reports.build(a.applicationContext) }.getOrElse { "Couldn't build the report: $it" }
            withContext(Dispatchers.Main) { if (!a.isFinishing) then(report) }
        }
    }

    private fun showText(a: SettingsActivity, title: String, text: String) {
        val view = android.widget.TextView(a).apply {
            // The newest lines are what matter: show the end of a very long log.
            this.text = if (text.length > 120_000) "…\n" + text.takeLast(120_000) else text
            textSize = 11f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextColor(0xFFE5E5E5.toInt())
            setPadding(U.s(20f), U.s(8f), U.s(20f), U.s(8f))
            isFocusable = true
        }
        val scroll = android.widget.ScrollView(a).apply { addView(view) }
        dialog(a).setTitle(title).setView(scroll).setPositiveButton("Close", null).show().also { d ->
            U.freshOk(d)
            d.window?.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
            // Start at the newest lines.
            scroll.post { scroll.fullScroll(android.view.View.FOCUS_DOWN) }
        }
    }

    private fun showLink(a: SettingsActivity, url: String) {
        val view = android.widget.TextView(a).apply {
            text = url
            textSize = 28f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(U.s(24f), U.s(16f), U.s(24f), U.s(8f))
        }
        dialog(a).setTitle("Report sent: pass on this link").setView(view).setPositiveButton("Done", null).show().also { U.freshOk(it) }
    }

    // ------------------------------------------------------------------ Hidden titles

    private fun hidden(a: SettingsActivity) {
        a.header("Hidden titles", "Titles you hid (hold OK on a poster → Hide this title) don't show in rows, search or recommendations. " +
            "Select one to show it again.")
        val all = com.goat.home.cs.Library.allHidden()
        if (all.isEmpty()) { a.note("Nothing hidden."); return }
        if (all.size > 1) a.item("Show all of them again", "${all.size} titles", null, {
            confirm(a, "Show all ${all.size} hidden titles again?", null, "Show all") {
                all.forEach { (p, b) -> com.goat.home.cs.Library.unhide(p.id, b.apiName, b.url) }
                a.redraw()
            }
        }, null)
        all.groupBy { it.second.apiName }.forEach { (apiName, list) ->
            a.section(apiName.uppercase())
            list.forEach { (profile, b) ->
                a.item(b.name, (b.type?.let { "$it · " } ?: "") + "hidden for ${profile.name}", { "Show again" },
                    { com.goat.home.cs.Library.unhide(profile.id, b.apiName, b.url); a.redraw() }, null)
            }
        }
    }

    // ------------------------------------------------------------------ Remote buttons

    private fun buttons(a: SettingsActivity) {
        a.header("Remote buttons", "Give a button of your remote a job: open an extension, an app, Live TV or Goat Home, from anywhere. " +
            "Moving, OK, Back, Home, power and volume keep their own jobs.")
        val on = DefaultHome.homeButtonOn(a)
        a.item("Home button helper", if (on) "On: your buttons work everywhere" else "Off: switch it on, the buttons need it",
            { if (on) "On" else "Off" }, { a.homeButton() }, null)
        a.section("YOUR BUTTONS")
        val mapped = RemoteButtons.mapped(a)
        if (mapped.isEmpty()) a.note("None yet.")
        mapped.forEach { code ->
            a.item(RemoteButtons.keyName(code), "Hold OK to remove", { RemoteButtons.describe(a, RemoteButtons.get(a, code)) },
                { chooseAction(a, code) }, { RemoteButtons.set(a, code, null); a.redraw() })
        }
        a.section("ADD")
        a.item("Add a button", "Then press the button on your remote", null, { captureButton(a) }, null)
    }

    /** "Press the button now": the next button pressed (not a reserved one) is the one to set. */
    private fun captureButton(a: SettingsActivity) {
        val d = dialog(a).setTitle("Press a button on your remote")
            .setMessage("A colour button, a number, an app button (Netflix, YouTube, Prime Video…) or another one. " +
                "Buttons that already have a job here are changed from the list.")
            .setNegativeButton("Cancel", null).create()
        d.setOnKeyListener { dialog, code, e ->
            if (e.action != android.view.KeyEvent.ACTION_DOWN || RemoteButtons.reserved(code)) return@setOnKeyListener false
            dialog.dismiss()
            chooseAction(a, code)
            true
        }
        d.show()
    }

    /** What [code] opens: Goat Home, Live TV, an extension or an app. */
    private fun chooseAction(a: SettingsActivity, code: Int) {
        val name = RemoteButtons.keyName(code)
        val kinds = listOf("An extension", "An app", "Live TV", "Goat Home", "Nothing (remove)")
        choose(a, "$name opens…", kinds) { k ->
            when (k) {
                0 -> {
                    val tiles = CsBridge.tiles()
                    if (tiles.isEmpty()) { App.toast("No extensions installed yet"); return@choose }
                    choose(a, "$name opens the extension…", tiles.map { it.apiName }) { i -> RemoteButtons.set(a, code, "ext:" + tiles[i].apiName); a.redraw() }
                }
                1 -> {
                    val apps = Apps.load(a.applicationContext).sortedBy { it.label.lowercase() }
                    choose(a, "$name opens the app…", apps.map { it.label }) { i -> RemoteButtons.set(a, code, "app:" + apps[i].pkg); a.redraw() }
                }
                2 -> { RemoteButtons.set(a, code, "live"); a.redraw() }
                3 -> { RemoteButtons.set(a, code, "home"); a.redraw() }
                else -> { RemoteButtons.set(a, code, null); a.redraw() }
            }
            if (k in 2..3 && !DefaultHome.homeButtonOn(a)) App.toast("Switch the Home button helper on for your buttons to work")
        }
    }

    // ------------------------------------------------------------------ Updates and backup

    private fun backup(a: SettingsActivity) {
        a.header("Updates and backup", null)

        a.section("APP UPDATES")
        a.switchItem("Check for updates", "Once a day, from this launcher's GitHub releases (${Updates.REPO}). Updates download and install here.",
            { Updates.auto }, { Updates.auto = it }, null)
        a.item("Check now", null, { "version ${Updates.versionName(a)}" }, {
            App.toast("Checking…")
            App.scope.launch {
                val r = runCatching { Updates.check() }
                withContext(Dispatchers.Main) {
                    r.onFailure { App.toast("Couldn't check: ${it.message}") }
                    r.onSuccess { rel ->
                        if (rel == null) App.toast("Goat Home is up to date")
                        else confirm(a, "An update is available", rel.notes.take(300).ifBlank { null }, "Install") {
                            App.toast("Downloading the update…")
                            App.scope.launch {
                                runCatching { Updates.install(a, rel) }.onFailure { App.toast("Couldn't update: ${it.message}") }
                            }
                        }
                    }
                }
            }
        }, null)

        a.section("BACKUP FILE")
        a.note("Settings, profiles, My list, history and progress, catalogue layouts, repositories, the list of extensions and their " +
            "settings, and Live TV sources, in one file in Downloads/Goat Home. Extension files aren't in it: they download again after a restore.")
        a.item("Back up", null, null, {
            work(a) { "Saved ${withContext(Dispatchers.IO) { Backup.save(a) }}" }
        }, null)
        a.item("Restore", "From a backup in Downloads/Goat Home, or choose a file", null, {
            val found = Backup.list(a)
            val options = found.map { it.first } + "Choose a file…"
            choose(a, "Restore from", options) { i ->
                if (i == found.size) pick(a, PICK_BACKUP, "application/json", "*/*")
                else confirm(a, "Restore ${found[i].first}?", "This replaces Goat Home's settings, profiles and lists with the backup's. Goat Home restarts.", "Restore") {
                    restore(a, found[i].second)
                }
            }
        }, null)
    }

    private fun restore(a: SettingsActivity, uri: Uri) {
        App.scope.launch {
            val r = runCatching { withContext(Dispatchers.IO) { Backup.restore(a, uri) } }
            withContext(Dispatchers.Main) {
                r.onFailure { App.toast("Couldn't restore: ${it.message}") }
                r.onSuccess {
                    App.toast("Restored. Goat Home restarts now.")
                    // A fresh start loads the restored data; missing extension files download again.
                    U.MAIN.postDelayed({
                        a.startActivity(Intent(a, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                        android.os.Process.killProcess(android.os.Process.myPid())
                    }, 1200)
                }
            }
        }
    }
}
