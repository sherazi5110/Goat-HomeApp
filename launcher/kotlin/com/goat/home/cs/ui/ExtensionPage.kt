package com.goat.home.cs.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import com.lagradost.cloudstream3.isEpisodeBased
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lagradost.cloudstream3.AnimeLoadResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.SearchResponse
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.goat.home.cs.App
import com.goat.home.cs.Bookmark
import com.goat.home.cs.Engine
import com.goat.home.cs.Library
import com.goat.home.cs.Profiles
import com.goat.home.cs.Titles
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class Tab(val label: String) { HOME("Home"), MY_LIST("My list"), HISTORY("History") }

/**
 * An extension opened from Home like an app. Top row: the extension's name, the date and time, Edit catalogue,
 * Home and My list, Search, and the profile (Switch profile, Edit profile, Exit). Then a big banner with the
 * selected title and the extension's catalogue rows. Each extension uses its own profile, and each profile keeps
 * its own Continue watching, My list, watched marks and catalogue layout.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ExtensionScreen(screen: Screen.Extension) {
    val (api, loading) = rememberProvider(screen.apiName)
    if (api == null) { Missing(screen.apiName, loading); return }

    var profileVersion by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) { val off = Profiles.onChange { profileVersion++ }; onDispose { off() } }
    val profile = remember(profileVersion, api) { Profiles.activeFor(api.name) }
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }

    val cacheKey = "${profile.id}|${api.name}"
    val load = remember(cacheKey, HomeLoads.generation) { HomeLoads.get(cacheKey, api) }
    val sections = load.sections
    val done = load.done
    var libVersion by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) { val off = Library.onChange { libVersion++ }; onDispose { off() } }
    val resume = remember(libVersion, api, profile) { Library.continueWatching(api.name) }
    val myList = remember(libVersion, api, profile) { Library.bookmarks(api.name) }
    val history = remember(libVersion, api, profile) { Library.history(api.name) }

    // The banner: 10 random titles from the extension's rows, picked once (when the first rows have come in).
    var picks by remember(cacheKey) { mutableStateOf(emptyList<SearchResponse>()) }
    val enough = sections.size >= 2 || (done && sections.isNotEmpty())
    LaunchedEffect(cacheKey, enough) {
        if (enough && picks.isEmpty()) picks = sections.flatMap { it.list.list }.distinctBy { it.url }.shuffled().take(10)
    }
    val heroFocus = remember { FocusRequester() }
    LaunchedEffect(picks.isNotEmpty()) { if (picks.isNotEmpty()) runCatching { delay(80); heroFocus.requestFocus() } }

    var clearing by remember { mutableStateOf(false) }
    if (clearing) SimpleDialog("Clear the history of ${api.name}?", { clearing = false }, confirm = "Clear", onConfirm = {
        clearing = false; Library.clearHistory(api.name)
    }) { Text("Everything watched in ${api.name} by ${profile.name} is forgotten, including Continue watching. My list stays.", style = MaterialTheme.typography.bodyMedium) }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    // The top row stays put while the page scrolls under it (solid once the banner has gone up).
    val scrolled by androidx.compose.runtime.remember { androidx.compose.runtime.derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 200 } }
    LaunchedEffect(tab) { list.scrollToItem(0) }
    val pageScope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize()) {
        // Rows stay at one height while you move sideways; the page only moves when you go to another row.
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.foundation.gestures.LocalBringIntoViewSpec provides rememberPageScrolling()) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 40.dp)) {
            item(key = "top") {
                // Back up to the banner: show all of it.
                if (tab == Tab.HOME && picks.isNotEmpty()) Banner(api, picks, heroFocus) { pageScope.launch { list.animateScrollToItem(0) } }
                else Spacer(Modifier.height(84.dp))
            }
            if (tab == Tab.HOME) {
                if (resume.isNotEmpty()) item(key = "resume") {
                    Column(Modifier.padding(top = 6.dp)) {
                        RowTitle("Continue watching · ${profile.name}")
                        TvRow(Modifier.stopAtRowEnd(), contentPadding = PaddingValues(horizontal = 48.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            uniqueItems(resume, key = { it.url }) { e -> ResumeCard(e) }
                        }
                    }
                }
                uniqueItems(sections, key = { "${it.section.name}|${it.list.name}" }) { s ->
                    val horizontal = s.list.isHorizontalImages
                    Column(Modifier.padding(top = 6.dp)) {
                        RowTitle(s.list.name, "View all") { Nav.open(Screen.Catalog(api.name, s.section.name)) }
                        TvRow(Modifier.stopAtRowEnd(), contentPadding = PaddingValues(horizontal = 48.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            uniqueItems(s.list.list, key = { it.url }) { item ->
                                PosterCard(item, if (horizontal) 220.dp else 120.dp, landscape = horizontal) { openTitle(item) }
                            }
                        }
                    }
                }
                if (sections.isEmpty() && done) item(key = "empty") {
                    EmptyState("Nothing to show", Engine.homeErrors[api.name] ?: if (api.hasMainPage) "This extension's catalogue came back empty, or every row is hidden (Edit catalogue)."
                        else "This extension has no catalogue: use Search.", Modifier.fillMaxWidth(), button = "Search") { Nav.open(Screen.Search(api.name)) }
                }
                if (!done) item(key = "loading") { StillLoading(api.name, load) }
            } else if (tab == Tab.HISTORY) {
                item(key = "history-title") {
                    Row(Modifier.fillMaxWidth().padding(end = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { RowTitle("History · ${profile.name}") }
                        if (history.isNotEmpty()) PillButton("Clear history", Icons.Filled.Delete, primary = false, compact = true) { clearing = true }
                    }
                }
                if (history.isEmpty()) item(key = "history-empty") {
                    EmptyState("Nothing watched yet", "Titles you watch in ${api.name} show here. Hold OK on one to remove it.", Modifier.fillMaxWidth())
                }
                uniqueItems(history.chunked(6), key = { row -> "h|" + row.first().url }) { row ->
                    Row(Modifier.padding(horizontal = 48.dp, vertical = 8.dp).stopAtRowEnd(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        row.forEach { e -> HistoryCard(e) }
                    }
                }
            } else {
                item(key = "mylist-title") { RowTitle("My list · ${profile.name}") }
                if (myList.isEmpty()) item(key = "mylist-empty") {
                    EmptyState("My list is empty", "Add titles with \"Add to My list\" on their page. Each profile has its own list.", Modifier.fillMaxWidth())
                }
                uniqueItems(myList.chunked(8), key = { row -> "ml|" + row.first().url }) { row ->
                    Row(Modifier.padding(horizontal = 48.dp, vertical = 8.dp).stopAtRowEnd(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        row.forEach { b -> BookmarkCard(b) }
                    }
                }
            }
        }
        }
        Box(Modifier.fillMaxWidth().background(if (scrolled) Palette.background.copy(alpha = 0.94f) else Color.Transparent)
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = if (scrolled) 0f else 0.55f), Color.Transparent)))) {
            NavRow(api, tab, profile, onTab = { tab = it })
        }
    }
}

/** The spinner while rows come in; a slow extension says so, with how long and how many rows so far. */
@Composable
private fun StillLoading(name: String, load: HomeLoads.Load) {
    val now by produceState(System.currentTimeMillis()) { while (true) { delay(1000); value = System.currentTimeMillis() } }
    val seconds = ((now - load.started) / 1000).toInt()
    Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spinner(Modifier.height(64.dp))
        if (seconds >= 4) Text(
            "$name is slow to answer · ${seconds}s" + (if (load.expected > 0) " · ${load.sections.size} of ${load.expected} rows" else "") +
                "\nRows show as soon as they arrive. You can go back: it keeps loading.",
            style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun RowTitle(text: String, action: String? = null, onAction: (() -> Unit)? = null) {
    SectionTitle(text.uppercase(), Modifier.padding(start = 48.dp, end = 48.dp, top = 8.dp), action, onAction)
}

/** The top row: name | date • time, Edit catalogue, Home / My list, Search, profile. */
@Composable
private fun NavRow(api: MainAPI, tab: Tab, profile: Profiles.Profile, onTab: (Tab) -> Unit) {
    val context = LocalContext.current
    val now by produceState(Date()) { while (true) { value = Date(); delay(15_000) } }
    val date = remember { SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()) }
    val time = remember { android.text.format.DateFormat.getTimeFormat(context) }
    var menu by remember { mutableStateOf(false) }
    var switching by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Profiles.Profile?>(null) }

    Row(Modifier.fillMaxWidth().padding(start = 48.dp, end = 40.dp, top = 22.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        ExtensionLogo(api.name)
        Text("  |  ", color = Palette.muted, fontSize = 16.sp)
        Text("${date.format(now)}  •  ${time.format(now)}", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f), maxLines = 1)
        Spacer(Modifier.width(22.dp))
        NavPill("Edit catalogue", Icons.Filled.Tune) { Nav.open(Screen.EditCatalog(api.name)) }
        Spacer(Modifier.weight(1f))
        Tab.entries.forEach { t ->
            val on = t == tab
            Column(Modifier.padding(horizontal = 6.dp).card(RoundedCornerShape(8.dp), focusScale = 1.05f) { onTab(t) }.padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(t.label, style = MaterialTheme.typography.labelLarge, color = if (on) Color.White else Color.White.copy(alpha = 0.7f))
                Box(Modifier.padding(top = 5.dp).width(30.dp).height(3.dp).background(if (on) Palette.accent else Color.Transparent, RoundedCornerShape(2.dp)))
            }
        }
        Spacer(Modifier.weight(1f))
        NavPill("Search", Icons.Filled.Search) { Nav.open(Screen.Search(api.name)) }
        Spacer(Modifier.width(14.dp))
        Box {
            Row(Modifier.card(RoundedCornerShape(50), focusScale = 1.06f) { menu = true }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(profile, 40)
                Text(" ▾", color = Color.White, fontSize = 14.sp)
            }
            DropdownMenu(menu, { menu = false }, Modifier.freshOkOnly().background(Palette.surface)) {
                Text(profile.name, style = MaterialTheme.typography.labelMedium, color = Palette.muted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                DropdownMenuItem(text = { Text("Switch profile") }, leadingIcon = { Icon(Icons.Filled.People, null) }, onClick = { menu = false; switching = true })
                DropdownMenuItem(text = { Text("Edit profile") }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, onClick = { menu = false; editing = profile })
                DropdownMenuItem(text = { Text("Exit") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.ExitToApp, null) }, onClick = {
                    menu = false
                    // Back to the launcher's home screen.
                    Nav.stack.clear()
                    runCatching { context.startActivity(Intent(context, com.goat.home.HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    Nav.finish?.invoke()
                })
            }
        }
    }

    if (switching) SimpleDialog("Switch profile · ${api.name}", { switching = false }) {
        Profiles.all().forEach { p ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).card(RoundedCornerShape(12.dp), focusScale = 1.02f) {
                Profiles.setActive(api.name, p.id); switching = false; App.toast("${api.name} now uses ${p.name}")
            }.background(if (p.id == profile.id) Palette.accent.copy(alpha = 0.2f) else Palette.surfaceHigh, RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(p, 36)
                Text(p.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 12.dp).weight(1f))
                if (p.id == profile.id) Icon(Icons.Filled.Check, null, tint = Palette.accent)
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).card(RoundedCornerShape(12.dp), focusScale = 1.02f) {
            val p = Profiles.add("")
            Profiles.setActive(api.name, p.id)
            switching = false
            editing = p
        }.background(Palette.surfaceHigh, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Add, null, tint = Color.White)
            Text("Add profile", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 12.dp))
        }
    }
    editing?.let { p -> EditProfileDialog(p) { editing = null } }
}

@Composable
private fun EditProfileDialog(p: Profiles.Profile, onClose: () -> Unit) {
    var name by remember(p) { mutableStateOf(p.name) }
    var color by remember(p) { mutableIntStateOf(p.color) }
    SimpleDialog("Edit profile", onClose, confirm = "Save", onConfirm = {
        Profiles.update(p.copy(name = name.trim().ifBlank { p.name }, color = color)); onClose()
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(Profiles.Profile(p.id, name.ifBlank { p.name }, color), 56)
            OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") }, shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Palette.surfaceHigh, focusedContainerColor = Palette.surfaceHigh,
                    unfocusedBorderColor = Palette.outline, focusedBorderColor = Palette.accent),
                modifier = Modifier.padding(start = 16.dp).weight(1f))
        }
        Text("Colour", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Profiles.colors.forEach { c ->
                Box(Modifier.size(36.dp).card(CircleShape) { color = c }.background(Color(c), CircleShape)
                    .then(if (c == color) Modifier.border(3.dp, Color.White, CircleShape) else Modifier))
            }
        }
        Text("Each profile keeps its own Continue watching, My list, watched marks and catalogue layout.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 14.dp))
        if (Profiles.all().size > 1) Row(Modifier.padding(top = 12.dp).card(RoundedCornerShape(50)) { Profiles.remove(p.id); onClose() }
            .background(Color(0x33FF5252), RoundedCornerShape(50)).padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Delete, null, tint = Color(0xFFFF8A80), modifier = Modifier.size(18.dp))
            Text("Delete this profile and its data", style = MaterialTheme.typography.labelLarge, color = Color(0xFFFF8A80), modifier = Modifier.padding(start = 8.dp))
        }
    }
}

/**
 * The extension's logo in the top row (the Netflix N, prime video…): the one set on its Home tile, the service's,
 * or one found on the web for its name; else its name.
 */
@Composable
private fun ExtensionLogo(name: String) {
    val context = LocalContext.current
    val logo by produceState<String?>(com.goat.home.Brands.logoFor(context, name), name) {
        if (value == null) value = kotlinx.coroutines.suspendCancellableCoroutine { k ->
            com.goat.home.cs.CsBridge.webLogo(name) { url -> if (k.isActive) k.resumeWith(Result.success(url)) }
        }
    }
    var failed by remember(logo) { mutableStateOf(false) }
    if (logo != null && !failed) coil3.compose.AsyncImage(logo, name, contentScale = ContentScale.Fit, alignment = Alignment.CenterStart,
        onError = { failed = true }, modifier = Modifier.height(38.dp).widthIn(max = 220.dp))
    else Text(name, color = Palette.accent, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.widthIn(max = 260.dp))
}

/** A round avatar: the profile's colour with its initial. */
@Composable
fun Avatar(p: Profiles.Profile, size: Int) {
    Box(Modifier.size(size.dp).background(Color(p.color), CircleShape).border(2.dp, Color.White.copy(alpha = 0.25f), CircleShape), contentAlignment = Alignment.Center) {
        Text(p.name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size * 0.42f).sp)
    }
}

@Composable
private fun NavPill(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(Modifier.card(RoundedCornerShape(50), focusScale = 1.05f, onClick = onClick)
        .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(50)).border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(50))
        .padding(horizontal = 16.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp))
    }
}

/**
 * The banner: 10 random titles of the extension, one after another every 7 seconds, edge to edge with square
 * corners. Move it yourself with the ‹ › buttons (remote, mouse or touch), by swiping, or with ← → on the arrows;
 * after a manual move it waits a little longer before moving on.
 */
@Composable
private fun Banner(api: MainAPI, picks: List<SearchResponse>, focus: FocusRequester, onFocused: () -> Unit) {
    val scope = rememberCoroutineScope()
    val n = picks.size
    // A long strip that wraps around, starting in its middle.
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = n * 500) { n * 1000 }
    var touched by remember { mutableIntStateOf(0) }
    LaunchedEffect(pager, touched) {
        delay(if (touched > 0) 12_000 else 7_000)
        while (true) {
            if (!pager.isScrollInProgress) pager.animateScrollToPage(pager.currentPage + 1, animationSpec = androidx.compose.animation.core.tween(900))
            delay(7_000)
        }
    }
    // A swipe (touch or mouse drag) counts as moving it yourself.
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) touched++ }
    fun go(step: Int) { touched++; scope.launch { pager.animateScrollToPage(pager.currentPage + step, animationSpec = androidx.compose.animation.core.tween(500)) } }

    // Most of the screen: three quarters of its height.
    val height = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.76f).dp.coerceAtLeast(400.dp)
    val current = picks[pager.currentPage % n]
    Box(Modifier.fillMaxWidth().height(height).onFocusChanged { if (it.hasFocus) onFocused() }) {
        // The pages only show pictures and text; nothing on them can be selected.
        androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxSize().focusProperties { canFocus = false }, key = { it }) { page ->
            BannerPage(api, picks[page % n])
        }
        // Stream now / More info stay put over the pages and act on the title showing, so the selection is never
        // lost when the banner moves on to the next title.
        BannerButtons(api, current, focus, Modifier.align(Alignment.BottomStart).padding(start = 72.dp, bottom = 34.dp))
        // ‹ › for the remote, a mouse and touch.
        BannerArrow(false, Modifier.align(Alignment.CenterStart).padding(start = 8.dp)) { go(-1) }
        BannerArrow(true, Modifier.align(Alignment.CenterEnd).padding(end = 8.dp)) { go(1) }
        // Which of the 10 is showing.
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(n) { i ->
                val on = i == pager.currentPage % n
                Box(Modifier.size(width = if (on) 22.dp else 8.dp, height = 4.dp).background(if (on) Palette.accent else Color.White.copy(alpha = 0.35f)))
            }
        }
    }
}

@Composable
private fun BannerArrow(next: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.size(46.dp).card(androidx.compose.ui.graphics.RectangleShape, focusScale = 1.08f, onClick = onClick)
        .background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
        Icon(if (next) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            if (next) "Next" else "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
    }
}

/** The selected title's details, loaded when its banner page shows. */
@Composable
private fun rememberDetails(api: MainAPI, item: SearchResponse?): LoadResponse? {
    val details by produceState<LoadResponse?>(null, item?.url) {
        value = item?.let { Titles.cached(api, it.url) }
        if (value == null && item != null) {
            delay(300)
            value = runCatching { Titles.load(api, item.url) }.getOrNull()
        }
    }
    return details
}

/** One banner page: the backdrop, genres, title, year | cast | seasons, the plot, Stream now and All episodes, the age rating. */
@Composable
private fun BannerPage(api: MainAPI, item: SearchResponse) {
    val details = rememberDetails(api, item)
    Box(Modifier.fillMaxSize()) {
        NetImage(details?.backgroundPosterUrl ?: details?.posterUrl ?: item.posterUrl, Modifier.fillMaxSize(),
            details?.posterHeaders ?: item.posterHeaders, placeholder = false, alignment = Alignment.TopEnd)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
            0f to Palette.background, 0.35f to Palette.background.copy(alpha = 0.78f), 0.65f to Palette.background.copy(alpha = 0.15f), 1f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.6f), 0.2f to Color.Transparent, 0.75f to Color.Transparent, 1f to Palette.background)))
        // Room underneath for the buttons (see BannerButtons).
        Column(Modifier.align(Alignment.BottomStart).padding(start = 72.dp, bottom = 96.dp).widthIn(max = 640.dp)) {
            details?.tags?.takeIf { it.isNotEmpty() }?.let { tags ->
                Text(tags.take(3).joinToString("  |  ").uppercase(), style = MaterialTheme.typography.labelLarge, letterSpacing = 1.sp, maxLines = 1)
            }
            val logo = details?.logoUrl
            if (logo != null) NetImage(logo, Modifier.padding(vertical = 10.dp).height(72.dp).widthIn(max = 440.dp).fillMaxWidth(),
                contentScale = ContentScale.Fit, alignment = Alignment.CenterStart, placeholder = false)
            else Text(item.name, style = MaterialTheme.typography.displayLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 8.dp))
            val episodes = remember(details) { details?.let { Engine.playables(it) }.orEmpty() }
            val series = details is TvSeriesLoadResponse || details is AnimeLoadResponse
            val meta = buildList {
                details?.year?.let { add(it.toString()) }
                details?.actors?.firstOrNull()?.actor?.name?.let { add("WITH: $it") }
                if (series) {
                    val seasons = episodes.mapNotNull { it.season }.distinct().size
                    add(if (seasons > 0) "SEASONS: $seasons (${episodes.size} episodes)" else "${episodes.size} EPISODES")
                } else details?.duration?.takeIf { it > 0 }?.let { add(formatMinutes(it)) }
                item.scoreText()?.let { add("★ $it") }
            }
            if (meta.isNotEmpty()) Text(meta.joinToString("   |   "), style = MaterialTheme.typography.titleSmall, maxLines = 1)
            details?.plot?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 10.dp))
            }
        }
        details?.contentRating?.takeIf { it.isNotBlank() }?.let { rating ->
            Row(Modifier.align(Alignment.BottomEnd).padding(bottom = 40.dp).background(Color.Black.copy(alpha = 0.45f)), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(5.dp).height(40.dp).background(Palette.accent))
                Text(rating, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 16.dp, end = 64.dp))
            }
        }
    }
}

/** Stream now and More info (All episodes for a series) for the title the banner shows. */
@Composable
private fun BannerButtons(api: MainAPI, item: SearchResponse, focus: FocusRequester, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val series = item.type?.isEpisodeBased() == true
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        HeroButton("STREAM NOW", Icons.Filled.PlayArrow, filled = true, modifier = Modifier.focusRequester(focus)) {
            scope.launch {
                val r = Titles.cached(api, item.url) ?: runCatching { Titles.load(api, item.url) }.getOrNull()
                val target = r?.let { Playback.resumeTarget(api, it) }
                if (r == null || target == null) { App.toast("Couldn't load ${item.name}"); openTitle(item) }
                else Playback.play(api, r, target)
            }
        }
        HeroButton(if (series) "ALL EPISODES" else "MORE INFO", if (series) Icons.AutoMirrored.Filled.List else Icons.Filled.Info, filled = false) { openTitle(item) }
    }
}

@Composable
private fun HeroButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, filled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = androidx.compose.ui.graphics.RectangleShape
    Row(modifier.card(shape, focusScale = 1.05f, onClick = onClick)
        .then(if (filled) Modifier.background(Palette.accent, shape) else Modifier.border(1.5.dp, Color.White, shape))
        .padding(horizontal = 20.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (filled) Color.Black else Color.White, letterSpacing = 0.5.sp)
        Icon(icon, null, tint = if (filled) Color.Black else Color.White, modifier = Modifier.padding(start = 8.dp).size(18.dp))
    }
}

@Composable
private fun BookmarkCard(b: Bookmark) {
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.width(120.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).card(onLongClick = { menu = true }) { Nav.open(Screen.Details(b.apiName, b.url, b.name, b.posterUrl)) }) {
            NetImage(b.posterUrl, Modifier.fillMaxSize())
            DropdownMenu(menu, { menu = false }, Modifier.freshOkOnly()) {
                DropdownMenuItem(text = { Text("More info") }, onClick = { menu = false; Nav.open(Screen.Details(b.apiName, b.url, b.name, b.posterUrl)) })
                DropdownMenuItem(text = { Text("Remove from My list") }, onClick = { menu = false; Library.toggleBookmark(b) })
            }
        }
        Text(b.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
    }
}

/** A watched title: artwork, how far, when. OK opens it; hold OK to resume, remove or open it. */
@Composable
private fun HistoryCard(e: com.goat.home.cs.WatchEntry) {
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    val date = remember(e.updatedAt) { java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(Date(e.updatedAt)) }
    Column(Modifier.width(220.dp)) {
        Box(Modifier.fillMaxWidth().height(124.dp).card(RoundedCornerShape(10.dp), onLongClick = { menu = true }) {
            Nav.open(Screen.Details(e.apiName, e.url, e.name, e.posterUrl))
        }) {
            NetImage(e.backdropUrl ?: e.posterUrl, Modifier.fillMaxSize())
            if (e.finished) Icon(Icons.Filled.Check, "Watched", tint = Palette.watched, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp))
            else ProgressLine(e.progress.toFloat(), Modifier.align(Alignment.BottomStart))
            DropdownMenu(menu, { menu = false }, Modifier.freshOkOnly()) {
                if (!e.finished) DropdownMenuItem(text = { Text("Resume") }, onClick = { menu = false; Playback.resume(scope, e.apiName, e.url) })
                DropdownMenuItem(text = { Text("More info") }, onClick = { menu = false; Nav.open(Screen.Details(e.apiName, e.url, e.name, e.posterUrl)) })
                DropdownMenuItem(text = { Text("Remove from history") }, onClick = { menu = false; Library.removeHistory(e.apiName, e.url) })
            }
        }
        Text(e.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        Text(listOfNotNull(e.episodeLabel, if (e.finished) "Watched" else "${(e.progress * 100).toInt()}%", date).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, maxLines = 1)
    }
}
