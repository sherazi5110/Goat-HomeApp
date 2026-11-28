package com.horizon.home.cs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.horizon.home.cs.App
import com.horizon.home.cs.LiveTv
import com.horizon.home.cs.PluginManager
import com.horizon.home.cs.PluginWrapper
import com.horizon.home.cs.RepositoryManager
import com.horizon.home.cs.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun Field(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, password: Boolean = false) {
    OutlinedTextField(value, onChange, singleLine = true, placeholder = { Text(placeholder) }, shape = RoundedCornerShape(14.dp),
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Uri),
        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Palette.surface, focusedContainerColor = Palette.surface,
            unfocusedBorderColor = Palette.outline, focusedBorderColor = Palette.accent),
        modifier = modifier)
}

/** One line of a settings list: an icon, a title, a detail, and buttons at its end. */
@Composable
private fun ListRow(title: String, detail: String?, iconUrl: String? = null, warning: Boolean = false, onClick: (() -> Unit)? = null,
                    actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().background(Palette.surface, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).then(if (onClick != null) Modifier.card(RoundedCornerShape(10.dp), focusScale = 1.02f, onClick = onClick) else Modifier).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (iconUrl != null) NetImage(iconUrl, Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
            Column(Modifier.padding(start = if (iconUrl != null) 12.dp else 0.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (warning) Color(0xFFFF8A80) else Palette.muted, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { actions() }
    }
}

/** The name an extension link gives its file ("…/Netflix.cs3" → "Netflix"). */
private fun nameFromLink(url: String) = url.substringBefore('?').substringAfterLast('/').removeSuffix(".cs3").ifBlank { "Extension" }

/**
 * Settings → Extensions: add a CloudStream repository by its link, a cloudstreamrepo:// link or a shortcode (the
 * same ones the official app accepts), or install one extension straight from its .cs3 link; then install, update
 * and remove extensions. Each installed extension shows on Home as a tile and opens like an app.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ExtensionsSettingsScreen() {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val version by PluginManager.version.collectAsState()
    var repos by remember { mutableStateOf(RepositoryManager.getRepositories()) }
    val installed = remember(version) { PluginManager.installed().sortedBy { (it.name ?: it.internalName).lowercase() } }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf<String?>(null) }
    val expanded = remember { mutableStateMapOf<String, List<PluginWrapper>?>() }
    var settingsVersion by remember { mutableIntStateOf(0) }

    fun loadRepo(url: String) {
        expanded[url] = null
        scope.launch {
            val list = withContext(Dispatchers.IO) { repos.firstOrNull { it.url == url }?.let { RepositoryManager.getRepoPlugins(it) } }
            expanded[url] = list.orEmpty()
            if (list == null) App.toast("Couldn't read this repository")
        }
    }

    fun add() {
        val text = input.trim()
        if (text.isEmpty()) return
        busy = "Adding…"
        scope.launch {
            if (text.substringBefore('?').endsWith(".cs3", true)) {
                // One extension, straight from its link.
                val name = nameFromLink(text)
                val ok = withContext(Dispatchers.IO) {
                    PluginManager.installFile(text, null, name, RepositoryManager.pluginPath(name, "direct-links", "cs3"), null, load = true)
                }
                App.toast(if (ok) "Installed $name" else "Couldn't install that extension link")
                if (ok) input = ""
            } else {
                val result = withContext(Dispatchers.IO) { runCatching { RepositoryManager.addRepository(text) } }
                result.onSuccess {
                    repos = RepositoryManager.getRepositories()
                    input = ""
                    App.toast("Added ${it.name}: choose its extensions below")
                    loadRepo(it.url)
                }.onFailure { App.toast(it.message ?: "Not a repository") }
            }
            busy = null
            PluginManager.bumpVersion()
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 36.dp, end = 36.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            TopBar("Extensions") { busy?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = Palette.accent) } }
            Column(Modifier.padding(start = 56.dp).widthIn(max = 980.dp)) {
                Text("Add a CloudStream repository with its code (shortcode), its link (https://…/repo.json or cloudstreamrepo://…), " +
                    "or paste the link of a single extension (.cs3). Installed extensions show on Home under Streaming services and open like apps.",
                    style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Field(input, { input = it }, "Repository code or link, or an extension's .cs3 link", Modifier.weight(1f))
                    PillButton("Add", Icons.Filled.Add, Modifier.padding(start = 12.dp), compact = true) { add() }
                }
                FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton("Update all", Icons.Filled.SystemUpdateAlt, primary = false, compact = true) {
                        busy = "Updating…"
                        scope.launch {
                            val updated = withContext(Dispatchers.IO) { PluginManager.updateAll() }
                            busy = null
                            App.toast(if (updated.isEmpty()) "Everything is up to date" else "Updated ${updated.joinToString()}")
                        }
                    }
                    PillButton("Live TV sources", Icons.Filled.LiveTv, primary = false, compact = true) { Nav.open(Screen.LiveSources) }
                }
            }
        }

        item { SectionTitle("Repositories", Modifier.padding(top = 20.dp, bottom = 4.dp)) }
        if (repos.isEmpty()) item { Text("No repositories yet. Add one above.", style = MaterialTheme.typography.bodyMedium) }
        repos.forEach { repo ->
            item(key = "repo|${repo.url}") {
                val open = repo.url in expanded
                ListRow(repo.name, repo.description ?: repo.url, repo.iconUrl, onClick = { if (open) expanded.remove(repo.url) else loadRepo(repo.url) }) {
                    IconAction(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, if (open) "Hide" else "Show extensions") {
                        if (open) expanded.remove(repo.url) else loadRepo(repo.url)
                    }
                    IconAction(Icons.Filled.Delete, "Remove") {
                        RepositoryManager.removeRepository(repo.url)
                        repos = RepositoryManager.getRepositories()
                        expanded.remove(repo.url)
                        PluginManager.bumpVersion()
                    }
                }
            }
            if (repo.url in expanded) {
                val list = expanded[repo.url]
                if (list == null) item(key = "repo-loading|${repo.url}") { Spinner(Modifier.fillMaxWidth().padding(12.dp)) }
                else list.sortedBy { it.plugin.name.lowercase() }.forEach { w ->
                    item(key = "repo-plugin|${repo.url}|${w.plugin.internalName}") {
                        val p = w.plugin
                        val have = installed.firstOrNull { it.internalName == p.internalName }
                        val detail = listOfNotNull(
                            p.language?.uppercase(), p.tvTypes?.joinToString(), "v${p.version}",
                            when (p.status) { 0 -> "Down"; 2 -> "Slow"; 3 -> "Beta"; else -> null },
                            p.description,
                        ).joinToString(" · ")
                        Box(Modifier.padding(start = 40.dp)) {
                            ListRow(p.name, detail, p.iconUrl) {
                                when {
                                    have == null -> PillButton("Install", Icons.Filled.Download, compact = true) {
                                        busy = "Installing ${p.name}…"
                                        scope.launch {
                                            val r = withContext(Dispatchers.IO) { PluginManager.install(w) }
                                            busy = null
                                            App.toast(r.fold({ "Installed ${p.name}" }, { "Couldn't install ${p.name}: ${it.message}" }))
                                            PluginManager.bumpVersion()
                                        }
                                    }
                                    p.version > have.version -> PillButton("Update", Icons.Filled.SystemUpdateAlt, compact = true) {
                                        busy = "Updating ${p.name}…"
                                        scope.launch {
                                            val r = withContext(Dispatchers.IO) { PluginManager.install(w) }
                                            busy = null
                                            App.toast(r.fold({ "Updated ${p.name}" }, { "Couldn't update ${p.name}: ${it.message}" }))
                                            PluginManager.bumpVersion()
                                        }
                                    }
                                    else -> PillButton("Remove", Icons.Filled.Delete, primary = false, compact = true) {
                                        PluginManager.uninstall(p.internalName); PluginManager.bumpVersion()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { SectionTitle("Installed · ${installed.size}", Modifier.padding(top = 24.dp, bottom = 4.dp)) }
        if (installed.isEmpty()) item { Text("Nothing installed yet.", style = MaterialTheme.typography.bodyMedium) }
        installed.forEach { data ->
            item(key = "plugin|${data.internalName}") {
                val failure = PluginManager.failures[data.internalName]
                val loaded = PluginManager.loaded.values.firstOrNull { it.data.internalName == data.internalName }
                val providers = loaded?.providers.orEmpty()
                val detail = when {
                    failure != null -> "Failed to load: ${failure.message ?: failure}"
                    loaded != null -> listOfNotNull("v${loaded.data.version}", providers.joinToString { it.name }.ifBlank { null }).joinToString(" · ")
                    else -> "Loading…"
                }
                val settings = (loaded?.instance as? com.lagradost.cloudstream3.plugins.Plugin)?.openSettings
                ListRow(data.name ?: data.internalName, detail, data.iconUrl, warning = failure != null,
                    onClick = providers.firstOrNull()?.let { api -> { Nav.open(Screen.Extension(api.name)) } }) {
                    if (settings != null) IconAction(Icons.Filled.Settings, "Its settings") {
                        runCatching { settings.invoke(context) }.onFailure { App.toast("Couldn't open its settings: ${it.message ?: it}") }
                    }
                    if (failure != null) IconAction(Icons.Filled.Refresh, "Reinstall") {
                        scope.launch {
                            val r = withContext(Dispatchers.IO) { PluginManager.reinstall(data.internalName) }
                            PluginManager.bumpVersion()
                            r.onSuccess { App.toast("${data.name ?: data.internalName} works again") }
                                .onFailure { App.toast("Couldn't reinstall: ${it.message ?: it}") }
                        }
                    }
                    IconAction(Icons.Filled.Delete, "Uninstall") { PluginManager.uninstall(data.internalName); PluginManager.bumpVersion() }
                }
            }
        }

        item(key = "player") {
            SectionTitle("Player", Modifier.padding(top = 24.dp, bottom = 4.dp))
            Column(Modifier.widthIn(max = 980.dp)) {
                key(settingsVersion) {
                    SwitchRow("Start the best source by itself", "Off: the list of sources opens and you choose", Settings.autoPlay) { Settings.autoPlay = it; settingsVersion++ }
                    SwitchRow("Prepare sources on the title page", "Starts looking for sources while you read about a title, so Play starts sooner", Settings.prepareSources) { Settings.prepareSources = it; settingsVersion++ }
                    SwitchRow("Update extensions automatically", "Checks the repositories shortly after the projector starts", Settings.autoUpdateExtensions) { Settings.autoUpdateExtensions = it; settingsVersion++ }
                    Choice("Look for sources for", listOf(20, 40, 60, 90).map { it to "$it s" }, Settings.sourcesTimeoutSeconds) { Settings.sourcesTimeoutSeconds = it; settingsVersion++ }
                    Choice("Preferred quality", listOf(0 to "Best", 2160 to "4K", 1080 to "1080p", 720 to "720p"), Settings.preferredQuality) { Settings.preferredQuality = it; settingsVersion++ }
                    var lang by remember { mutableStateOf(Settings.audioLanguage) }
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Field(lang, { lang = it }, "Languages first, e.g. English, Hindi", Modifier.weight(1f))
                        PillButton("Save", null, Modifier.padding(start = 12.dp), compact = true) { Settings.audioLanguage = lang.trim(); App.toast("Saved") }
                    }
                }
            }
        }
    }
}

@Composable
private fun key(v: Int, content: @Composable () -> Unit) = androidx.compose.runtime.key(v) { content() }

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun <T> Choice(title: String, options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) {
    Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (v, label) ->
                val on = v == selected
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) Color.Black else Color.White, modifier = Modifier
                    .card(RoundedCornerShape(50)) { onPick(v) }
                    .background(if (on) Palette.accent else Palette.surfaceHigh, RoundedCornerShape(50))
                    .padding(horizontal = 16.dp, vertical = 8.dp))
            }
        }
    }
}

/**
 * Live TV sources (Stream Goat's): M3U playlists by address (with an optional XMLTV guide) and Xtream Codes logins,
 * plus how channels are checked and shown.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun LiveSourcesScreen() {
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    val sources = remember(version) { LiveTv.saved() }
    var kind by remember { mutableStateOf(LiveTv.Kind.M3U) }
    var url by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var epg by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 36.dp, end = 36.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            TopBar("Live TV sources") {
                if (busy) Spinner(Modifier.size(32.dp))
                PillButton("Open Live TV", Icons.Filled.LiveTv, primary = false, compact = true) { Nav.open(Screen.Live) }
            }
        }
        item { SectionTitle("Your sources", Modifier.padding(top = 8.dp, bottom = 4.dp)) }
        if (sources.isEmpty()) item { Text("No sources. Add a playlist below.", style = MaterialTheme.typography.bodyMedium) }
        sources.forEach { s ->
            item(key = s.id) {
                ListRow(s.name, "${s.kind.label} · ${if (s.enabled) "on" else "off"} · ${s.url}") {
                    PillButton(if (s.enabled) "On" else "Off", null, primary = s.enabled, compact = true) { LiveTv.setEnabled(s.id, !s.enabled); version++ }
                    IconAction(Icons.Filled.Delete, "Remove") { LiveTv.remove(s.id); version++ }
                }
            }
        }
        item {
            SectionTitle("Add a source", Modifier.padding(top = 24.dp, bottom = 4.dp))
            Column(Modifier.widthIn(max = 980.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiveTv.Kind.entries.forEach { k ->
                        val on = k == kind
                        Text(k.label, style = MaterialTheme.typography.labelLarge, color = if (on) Color.Black else Color.White, modifier = Modifier
                            .card(RoundedCornerShape(50)) { kind = k }
                            .background(if (on) Palette.accent else Palette.surfaceHigh, RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                }
                Field(url, { url = it }, if (kind == LiveTv.Kind.M3U) "Playlist address (https://…/playlist.m3u)" else "Server address (http://host:port)", Modifier.fillMaxWidth())
                if (kind == LiveTv.Kind.XTREAM) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(user, { user = it }, "Username", Modifier.weight(1f))
                    Field(pass, { pass = it }, "Password", Modifier.weight(1f), password = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field(name, { name = it }, "Name (optional)", Modifier.weight(1f))
                    Field(epg, { epg = it }, "TV guide address, XMLTV (optional)", Modifier.weight(1f))
                }
                PillButton("Add source", Icons.Filled.Add, compact = true) {
                    if (url.isBlank()) return@PillButton
                    busy = true
                    scope.launch {
                        val r = runCatching { LiveTv.add(kind, url, name, epg, user.ifBlank { null }, pass.ifBlank { null }) }
                        busy = false
                        r.onSuccess { (s, n) -> App.toast("Added ${s.name}: $n channels"); url = ""; name = ""; epg = ""; user = ""; pass = ""; version++ }
                            .onFailure { App.toast(it.message ?: "Couldn't add that source") }
                    }
                }
            }
        }
        item {
            SectionTitle("Channels", Modifier.padding(top = 24.dp, bottom = 4.dp))
            Column(Modifier.widthIn(max = 980.dp)) {
                key(version) {
                    SwitchRow("Refresh lists every day", "Channel lists and guides are fetched again once a day", LiveTv.refreshDaily) { LiveTv.refreshDaily = it; version++ }
                    SwitchRow("Check channels automatically", "Quietly tests the channels you see, so broken ones can be hidden", LiveTv.autoCheck) { LiveTv.autoCheck = it; version++ }
                    SwitchRow("Hide channels that don't work", null, LiveTv.hideNotWorking) { LiveTv.hideNotWorking = it; version++ }
                    SwitchRow("Hide region-locked channels", "Channels marked as playing only in their own country (${LiveTv.countryName(LiveTv.homeCountry)} is yours)", LiveTv.hideRegionLocked) { LiveTv.hideRegionLocked = it; version++ }
                    SwitchRow("Play channels with an expired certificate", "Public lists have many; the certificate must still be genuine", LiveTv.allowExpired) { LiveTv.allowExpired = it; version++ }
                    SwitchRow("Retry without encryption", "A playlist channel whose https address fails is tried once over http", LiveTv.retryPlain) { LiveTv.retryPlain = it; version++ }
                    SwitchRow("Show adult channel groups", null, LiveTv.showAdult) { LiveTv.showAdult = it; version++ }
                }
            }
        }
    }
}
