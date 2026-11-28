package com.goat.home.cs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SearchResponse
import com.goat.home.cs.Catalogs
import com.goat.home.cs.Engine
import com.goat.home.cs.Library
import com.goat.home.cs.PluginManager
import com.goat.home.cs.Titles
import com.goat.home.cs.WatchEntry
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.debounce

/**
 * Each extension's catalogue (per profile), loaded in the background and kept while Goat Home runs. Leaving the page
 * doesn't stop a slow extension: coming back shows the rows that have come in so far and goes on from there, and a
 * finished catalogue opens at once.
 */
internal object HomeLoads {
    class Load(val expected: Int) {
        val started = System.currentTimeMillis()
        val sections = androidx.compose.runtime.mutableStateListOf<Engine.HomeSection>()
        var done by androidx.compose.runtime.mutableStateOf(false)
        var job: kotlinx.coroutines.Job? = null
    }

    private val loads = HashMap<String, Load>()
    init { Catalogs.onChange { clear() } }

    /** Goes up when the loads are thrown away (rows edited), so open pages start a new one. */
    var generation by androidx.compose.runtime.mutableIntStateOf(0)
        private set

    fun clear() {
        synchronized(loads) { loads.values.forEach { it.job?.cancel() }; loads.clear() }
        generation++
    }

    /** The load of [key] (profile | extension): the one under way or finished, else a new one. Call on the main thread. */
    fun get(key: String, api: MainAPI): Load = synchronized(loads) {
        loads[key]?.takeIf { !(it.done && it.sections.isEmpty()) && (it.done || it.job?.isActive == true) }
            ?: Load(Catalogs.enabled(api).size).also { load ->
                loads[key] = load
                load.job = com.goat.home.cs.App.scope.launch(kotlinx.coroutines.Dispatchers.Main) {
                    android.util.Log.i("GoatHome", "${api.name}: loading its catalogue (${load.expected} rows)")
                    Engine.home(listOf(api)).collect { s ->
                        val i = load.sections.indexOfFirst { it.order > s.order }.let { if (it == -1) load.sections.size else it }
                        load.sections.add(i, s)
                    }
                    load.done = true
                    android.util.Log.i("GoatHome", "${api.name}: catalogue loaded, ${load.sections.size} rows in " +
                        "${System.currentTimeMillis() - load.started} ms" + (Engine.homeErrors[api.name]?.let { " · last error: $it" } ?: ""))
                }
            }
    }
}

/** Waits (briefly) for an extension that is still loading, e.g. right after the projector started. */
@Composable
fun rememberProvider(apiName: String): Pair<MainAPI?, Boolean> {
    val version by PluginManager.version.collectAsState()
    val ready by PluginManager.ready.collectAsState()
    val api = remember(apiName, version) { Engine.provider(apiName) }
    return api to (api == null && !ready)
}

@Composable
internal fun Missing(apiName: String, loading: Boolean) {
    Column(Modifier.fillMaxSize()) {
        TopBar(apiName)
        if (loading) Spinner(Modifier.fillMaxSize())
        else EmptyState("$apiName isn't installed", "Install it again in Settings → Extensions.", Modifier.fillMaxWidth(),
            button = "Extensions") { Nav.open(Screen.Extensions) }
    }
}

/** Back, a title, and buttons on the right. */
@Composable
fun TopBar(title: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 36.dp, end = 36.dp, top = 22.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(Icons.AutoMirrored.Filled.ArrowBack, "Back") { Nav.back() }
        Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 14.dp).weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { actions() }
    }
}

/** A Continue Watching card: wide artwork, title, episode and a progress bar. Hold OK: remove, mark as watched, more info. */
@Composable
fun ResumeCard(e: WatchEntry) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.width(220.dp).card(RoundedCornerShape(10.dp), onLongClick = { menu = true }) { Playback.resume(scope, e.apiName, e.url) }.background(Palette.card)) {
        Box(Modifier.fillMaxWidth().height(124.dp)) {
            NetImage(e.backdropUrl ?: e.posterUrl, Modifier.fillMaxSize())
            ProgressLine(e.progress.toFloat(), Modifier.align(Alignment.BottomStart))
            androidx.compose.material3.DropdownMenu(menu, { menu = false }, Modifier.freshOkOnly()) {
                androidx.compose.material3.DropdownMenuItem(text = { Text("Remove from Continue watching") },
                    onClick = { menu = false; Library.removeHistory(e.apiName, e.url) })
                androidx.compose.material3.DropdownMenuItem(text = { Text("Mark as watched") }, onClick = { menu = false; Library.markWatched(e) })
                androidx.compose.material3.DropdownMenuItem(text = { Text("More info") },
                    onClick = { menu = false; Nav.open(Screen.Details(e.apiName, e.url, e.name, e.posterUrl)) })
            }
        }
        Text(e.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp))
        Text(listOfNotNull(e.episodeLabel, "${((e.duration - e.position) / 60).toInt()}m left").joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, maxLines = 1, modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 8.dp, top = 2.dp))
    }
}

/** Search inside one extension only. */
@Composable
fun SearchScreen(screen: Screen.Search) {
    val (api, loading) = rememberProvider(screen.apiName)
    if (api == null) { Missing(screen.apiName, loading); return }
    var query by rememberSaveable { mutableStateOf(screen.query) }
    var submitted by rememberSaveable { mutableStateOf(screen.query) }
    var results by remember { mutableStateOf<List<SearchResponse>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(submitted) {
        if (submitted.isBlank()) return@LaunchedEffect
        results = null; error = null
        Engine.search(submitted, listOf(api)).collect { b -> results = b.results; error = b.error?.let { it.message ?: it.toString() } }
    }
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (screen.query.isBlank()) runCatching { field.requestFocus() } }
    LazyVerticalGrid(GridCells.Adaptive(140.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 36.dp, end = 36.dp, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Row(Modifier.fillMaxWidth().padding(top = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconAction(Icons.AutoMirrored.Filled.ArrowBack, "Back") { Nav.back() }
                    OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text("Search ${api.name}") },
                        leadingIcon = { Icon(Icons.Filled.Search, null) }, shape = RoundedCornerShape(50),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submitted = query.trim() }),
                        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Palette.surface, focusedContainerColor = Palette.surface,
                            unfocusedBorderColor = Color.Transparent, focusedBorderColor = Palette.accent),
                        modifier = Modifier.padding(start = 14.dp).weight(1f).widthIn(max = 640.dp).focusRequester(field))
                    PillButton("Search", Icons.Filled.Search, Modifier.padding(start = 12.dp), compact = true) { submitted = query.trim() }
                }
                Text("Searching only in ${api.name}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 58.dp, top = 8.dp, bottom = 8.dp))
            }
        }
        val r = results
        when {
            submitted.isBlank() -> {}
            r == null -> item(span = { GridItemSpan(maxLineSpan) }) { Spinner(Modifier.fillMaxWidth().height(200.dp)) }
            r.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState("No results", error ?: "${api.name} found nothing for \"$submitted\".", Modifier.fillMaxWidth())
            }
            else -> uniqueItems(r, key = { it.url }) { item -> PosterCard(item, 140.dp) { openTitle(item) } }
        }
    }
}

/** Every title of one catalogue row, page after page. */
@Composable
fun CatalogScreen(screen: Screen.Catalog) {
    val (api, loading) = rememberProvider(screen.apiName)
    if (api == null) { Missing(screen.apiName, loading); return }
    val section = remember(api) { api.mainPage.firstOrNull { it.name == screen.section } }
    val items = remember { mutableStateListOf<SearchResponse>() }
    var page by remember { mutableIntStateOf(1) }
    var hasNext by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var horizontal by remember { mutableStateOf(false) }
    val grid = rememberLazyGridState()
    LaunchedEffect(page) {
        if (section == null || !hasNext) return@LaunchedEffect
        busy = true
        val r = Engine.homePage(api, section, page)
        val list = r?.items?.firstOrNull()
        val fresh = list?.list.orEmpty().filter { n -> items.none { it.url == n.url } }
        horizontal = list?.isHorizontalImages == true
        items += fresh
        hasNext = r?.hasNext == true && fresh.isNotEmpty()
        busy = false
    }
    LaunchedEffect(grid) {
        snapshotFlow { grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.debounce(150).collect { last ->
            if (!busy && hasNext && last >= items.size - 6) page++
        }
    }
    LazyVerticalGrid(GridCells.Adaptive(if (horizontal) 240.dp else 140.dp), Modifier.fillMaxSize(), state = grid,
        contentPadding = PaddingValues(start = 36.dp, end = 36.dp, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) { TopBar("${api.name} · ${screen.section}", Modifier.padding(start = 0.dp)) }
        uniqueItems(items.toList(), key = { it.url }) { item -> PosterCard(item, if (horizontal) 240.dp else 140.dp, landscape = horizontal) { openTitle(item) } }
        if (busy) item(span = { GridItemSpan(maxLineSpan) }) { Spinner(Modifier.fillMaxWidth().height(120.dp)) }
        if (!busy && items.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            EmptyState("Nothing here", Engine.homeErrors[api.name] ?: "This row came back empty.", Modifier.fillMaxWidth())
        }
    }
}

/** Show, hide and reorder an extension's catalogue rows. */
@Composable
fun EditCatalogScreen(screen: Screen.EditCatalog) {
    val (api, loading) = rememberProvider(screen.apiName)
    if (api == null) { Missing(screen.apiName, loading); return }
    val entries = remember(api) { mutableStateListOf<Catalogs.Entry>().apply { addAll(Catalogs.all(api)) } }
    fun save() { Catalogs.save(api, entries.toList()) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 36.dp, end = 36.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            TopBar("Edit catalogue · ${api.name}", Modifier.padding(start = 0.dp)) {
                PillButton("Reset", Icons.Filled.Refresh, primary = false, compact = true) {
                    Catalogs.reset(api); entries.clear(); entries.addAll(Catalogs.all(api))
                }
            }
            Text("Choose which rows this extension shows, and their order. Changes are saved at once.",
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 58.dp, bottom = 12.dp))
        }
        if (entries.isEmpty()) item { EmptyState("No catalogue", "${api.name} has no catalogue rows: use its Search.", Modifier.fillMaxWidth()) }
        items(entries.size, key = { entries[it].section.name + "#" + it }) { i ->
            val e = entries[i]
            Row(Modifier.fillMaxWidth().widthIn(max = 900.dp).background(Palette.surface, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${i + 1}", style = MaterialTheme.typography.labelLarge, color = Palette.muted, modifier = Modifier.width(28.dp))
                Text(e.section.name, style = MaterialTheme.typography.titleMedium, color = if (e.enabled) Color.White else Palette.muted,
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                PillButton(if (e.enabled) "Shown" else "Hidden", if (e.enabled) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                    primary = e.enabled, compact = true) { entries[i] = e.copy(enabled = !e.enabled); save() }
                IconAction(Icons.Filled.KeyboardArrowUp, "Move up") {
                    if (i > 0) { entries.removeAt(i); entries.add(i - 1, e); save() }
                }
                IconAction(Icons.Filled.KeyboardArrowDown, "Move down") {
                    if (i < entries.lastIndex) { entries.removeAt(i); entries.add(i + 1, e); save() }
                }
            }
        }
    }
}
