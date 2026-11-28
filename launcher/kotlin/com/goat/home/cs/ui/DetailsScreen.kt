package com.goat.home.cs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lagradost.cloudstream3.AnimeLoadResponse
import com.lagradost.cloudstream3.LoadResponse
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.TvSeriesLoadResponse
import com.goat.home.cs.App
import com.goat.home.cs.Bookmark
import com.goat.home.cs.Engine
import com.goat.home.cs.Library
import com.goat.home.cs.Playable
import com.goat.home.cs.Titles

/** The title page (Stream Goat's): loads the title from its extension, then shows it. */
@Composable
fun DetailsScreen(screen: Screen.Details) {
    val (api, loadingApi) = rememberProvider(screen.apiName)
    var response by remember(screen, api) { mutableStateOf(api?.let { Titles.cached(it, screen.url) }) }
    var error by remember(screen) { mutableStateOf<String?>(null) }
    var attempt by remember(screen) { mutableIntStateOf(0) }

    LaunchedEffect(screen, attempt, api) {
        if (response != null || api == null) return@LaunchedEffect
        error = null
        runCatching { Titles.load(api, screen.url) }
            .onSuccess { r -> if (r == null) error = "The extension returned nothing for this title." else response = r }
            .onFailure { error = it.message ?: it.toString() }
    }

    val r = response
    when {
        api == null && !loadingApi -> Column { TopBar(screen.name); EmptyState("Couldn't open this title", "The extension ${screen.apiName} isn't installed.", Modifier.fillMaxWidth()) }
        api != null && r != null -> Details(api, r)
        error != null -> Column {
            TopBar(screen.name)
            EmptyState("Couldn't load this title", error!!, Modifier.fillMaxWidth(), button = "Try again") { attempt++ }
        }
        else -> Box(Modifier.fillMaxSize()) {
            NetImage(screen.posterUrl, Modifier.fillMaxSize().blur(24.dp), placeholder = false)
            Box(Modifier.fillMaxSize().background(Palette.background.copy(alpha = 0.8f)))
            TopBar(screen.name)
            Spinner(Modifier.fillMaxSize())
        }
    }
}

/**
 * The title page: the artwork blurred behind everything, the poster next to the title (or its logo), ratings,
 * plot, genres and one row of actions (Play / Resume, Sources, Trailer, Watched, My list); then cast, episodes by
 * season and similar titles.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Details(api: MainAPI, r: LoadResponse) {
    var libraryVersion by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val off = Library.onChange { libraryVersion++ }
        onDispose { off() }
    }
    val edge = 40.dp
    val context = LocalContext.current
    val playables = remember(r) { Engine.playables(r) }
    val isSeries = r is TvSeriesLoadResponse || r is AnimeLoadResponse
    val dubs = remember(playables) { playables.map { it.dub }.distinct() }
    var dub by remember(r) { mutableStateOf(dubs.firstOrNull()) }
    val seasons = remember(playables, dub) { playables.filter { it.dub == dub }.groupBy { it.season } }
    val target = remember(libraryVersion, r) { Playback.resumeTarget(api, r) }
    // Start finding the sources of what Play would start (after a moment on the page), so pressing it starts sooner.
    LaunchedEffect(target?.data) {
        val t = target ?: return@LaunchedEffect
        kotlinx.coroutines.delay(1200)
        Engine.prefetch(api, t.data)
    }
    var season by rememberSaveable(r.url) { mutableStateOf(target?.season ?: seasons.keys.firstOrNull()) }
    val episodes = seasons[season].orEmpty()
    val bookmarked = remember(libraryVersion, r) { Library.isBookmarked(api.name, r.url) }
    val allWatched = remember(libraryVersion, r) { playables.isNotEmpty() && playables.all { Library.isWatched(api.name, it.data) } }
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { kotlinx.coroutines.delay(60); playFocus.requestFocus() } }
    val backdrop = r.backgroundPosterUrl ?: r.posterUrl
    val plot = r.plot?.takeIf { it.isNotBlank() }
    val trailerUrl = r.trailers.firstOrNull()?.extractorUrl

    val pills: @Composable () -> Unit = {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            r.score?.toString(10)?.takeIf { it != "0" }?.let { Pill(it, label = "★", labelColor = Palette.imdb) }
            Tag(r.type.name)
            r.year?.let { Tag("$it") }
            r.contentRating?.takeIf { it.isNotBlank() }?.let { Tag(it) }
            if (isSeries) Tag("${playables.size} episodes")
            else r.duration?.takeIf { it > 0 }?.let { Tag(formatMinutes(it)) }
        }
    }
    val actions: @Composable () -> Unit = {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PlayButton(Playback.resumeLabel(api, r, target), Modifier.focusRequester(playFocus)) {
                target?.let { Playback.play(api, r, it) } ?: App.toast("Nothing to play yet")
            }
            ActionButton(Icons.AutoMirrored.Filled.List, "Sources") { target?.let { Playback.play(api, r, it, chooseSource = true) } }
            trailerUrl?.let { url ->
                ActionButton(Icons.Filled.PlayCircle, "Trailer") {
                    runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
                }
            }
            ActionButton(Icons.Filled.Check, if (allWatched) "Watched" else "Mark as watched", tint = if (allWatched) Palette.watched else Color.White) {
                if (allWatched) Library.markUnwatched(api.name, r.url, playables.map { it.data })
                else Library.markWatched(api.name, r.url, r.name, r.posterUrl, playables.map { it.data to it.label })
            }
            ActionButton(if (bookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, if (bookmarked) "In My list" else "Add to My list") {
                Library.toggleBookmark(Bookmark(api.name, r.url, r.name, r.posterUrl, r.type.name, System.currentTimeMillis()))
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        NetImage(backdrop, Modifier.fillMaxSize().blur(24.dp), r.posterHeaders, placeholder = false)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Palette.background.copy(alpha = 0.55f), 0.5f to Palette.background.copy(alpha = 0.82f), 1f to Palette.background.copy(alpha = 0.95f))))

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val columns = ((maxWidth - edge * 2) / 270.dp).toInt().coerceIn(2, 6)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
                item(key = "top") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = edge - 4.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White, modifier = Modifier
                            .size(44.dp).card(CircleShape) { Nav.back() }.background(Color.Black.copy(alpha = 0.35f), CircleShape).padding(10.dp))
                        Spacer(Modifier.weight(1f))
                        Text(api.name, style = MaterialTheme.typography.labelSmall, modifier = Modifier
                            .border(1.dp, Palette.outline, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                }
                item(key = "hero") {
                    Row(Modifier.padding(horizontal = edge, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        NetImage(r.posterUrl, Modifier.width(220.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)), r.posterHeaders)
                        Column(Modifier.padding(start = 32.dp).widthIn(max = 860.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            TitleOrLogo(r, 110.dp)
                            pills()
                            plot?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = Palette.muted, maxLines = 5, overflow = TextOverflow.Ellipsis) }
                            r.tags?.takeIf { it.isNotEmpty() }?.let { Genres(it) }
                            actions()
                        }
                    }
                }
                r.actors?.takeIf { it.isNotEmpty() }?.let { cast ->
                    item(key = "cast") {
                        Column(Modifier.padding(top = 24.dp)) {
                            SectionTitle("Cast", Modifier.padding(horizontal = edge))
                            LazyRow(Modifier.stopAtRowEnd(), contentPadding = PaddingValues(horizontal = edge, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                items(cast.take(30)) { a ->
                                    Column(Modifier.width(104.dp).card(RoundedCornerShape(12.dp)) { Nav.open(Screen.Search(api.name, a.actor.name)) },
                                        horizontalAlignment = Alignment.CenterHorizontally) {
                                        NetImage(a.actor.image, Modifier.size(92.dp).clip(CircleShape))
                                        Text(a.actor.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                                        (a.roleString ?: a.voiceActor?.name)?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    }
                                }
                            }
                        }
                    }
                }
                if (isSeries) {
                    item(key = "episodes-head") {
                        Text("Episodes", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = edge, top = 24.dp))
                        if (dubs.size > 1) Chips(dubs.map { (it ?: "Default") to null }, dubs.indexOf(dub), edge) { dub = dubs[it] }
                        val keys = seasons.keys.toList()
                        if (keys.size > 1 || keys.firstOrNull() != null) Chips(
                            keys.map { k -> (k?.let { "Season $it" } ?: "Episodes") to seasons[k]!!.size }, keys.indexOf(season), edge,
                        ) { season = keys[it] }
                    }
                    uniqueItems(episodes.chunked(columns), key = { row -> "eps|${row.first().dub}|${row.first().data}" }) { row ->
                        Row(Modifier.padding(horizontal = edge, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            row.forEach { ep -> EpisodeCard(api, r, ep, libraryVersion, Modifier.weight(1f)) }
                            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                r.recommendations?.takeIf { it.isNotEmpty() }?.let { recs ->
                    item(key = "recs") {
                        Column(Modifier.padding(top = 24.dp)) {
                            SectionTitle("More like this", Modifier.padding(horizontal = edge))
                            LazyRow(Modifier.stopAtRowEnd(), contentPadding = PaddingValues(horizontal = edge, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                uniqueItems(recs, key = { it.url }) { item -> PosterCard(item, 140.dp) { openTitle(item) } }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TitleOrLogo(r: LoadResponse, logoHeight: Dp) {
    var logoFailed by remember(r) { mutableStateOf(false) }
    val logo = r.logoUrl
    if (logo != null && !logoFailed) coil3.compose.AsyncImage(
        model = logo, contentDescription = r.name, contentScale = ContentScale.Fit,
        alignment = Alignment.CenterStart, onError = { logoFailed = true },
        modifier = Modifier.height(logoHeight).widthIn(max = 420.dp),
    ) else Text(r.name, style = MaterialTheme.typography.displayLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Tag(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = Palette.muted, modifier = Modifier
        .background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(6.dp))
        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(6.dp))
        .padding(horizontal = 8.dp, vertical = 5.dp))
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Genres(tags: List<String>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        tags.take(12).forEach { t ->
            Text(t, style = MaterialTheme.typography.labelMedium, color = Palette.muted, modifier = Modifier
                .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 6.dp))
        }
    }
}

/** The white main button: "Play S1E1", "Resume S1 E2 · 11:08". */
@Composable
private fun PlayButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(modifier.widthIn(min = 200.dp).card(shape, focusScale = 1.04f, onClick = onClick).background(Color.White, shape)
        .padding(horizontal = 20.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Icon(Icons.Filled.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(22.dp))
        Text(text, style = MaterialTheme.typography.labelLarge, color = Color.Black, modifier = Modifier.padding(start = 8.dp), maxLines = 1)
    }
}

@Composable
private fun ActionButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(Modifier.card(shape, focusScale = 1.04f, onClick = onClick)
        .background(Color.White.copy(alpha = 0.07f), shape).border(1.dp, Color.White.copy(alpha = 0.12f), shape)
        .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp), maxLines = 1)
    }
}

/** Season (or dub) chips; the selected one is filled, each shows its episode count. */
@Composable
private fun Chips(labels: List<Pair<String, Int?>>, selected: Int, edge: Dp, onSelect: (Int) -> Unit) {
    LazyRow(Modifier.stopAtRowEnd(), contentPadding = PaddingValues(horizontal = edge, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(labels.size) { i ->
            val shape = RoundedCornerShape(50)
            val (label, count) = labels[i]
            Row(Modifier.card(shape) { onSelect(i) }
                .background(if (i == selected) Palette.accent else Color.White.copy(alpha = 0.08f), shape)
                .padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = if (i == selected) Color.Black else Color.White)
                count?.let { Text("$it", style = MaterialTheme.typography.labelMedium, color = (if (i == selected) Color.Black else Color.White).copy(alpha = 0.7f), modifier = Modifier.padding(start = 6.dp)) }
            }
        }
    }
}

private fun Playable.code(): String = listOfNotNull(season?.let { "S$it" }, episode?.let { "EPISODE $it" }).joinToString(" · ")

/** An episode card (still, "S1 · EPISODE 1", title, two lines of plot, progress, ✓). Hold OK for its menu. */
@Composable
private fun EpisodeCard(api: MainAPI, r: LoadResponse, ep: Playable, libraryVersion: Int, modifier: Modifier) {
    val progress = remember(libraryVersion, ep) { Library.progress(api.name, ep.data) }
    val watched = remember(libraryVersion, ep) { Library.isWatched(api.name, ep.data) }
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        Column(Modifier.fillMaxWidth().card(RoundedCornerShape(10.dp), focusScale = 1.04f, onLongClick = { menu = true }) { Playback.play(api, r, ep) }
            .background(Palette.card, RoundedCornerShape(10.dp))) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                NetImage(ep.posterUrl ?: r.backgroundPosterUrl ?: r.posterUrl, Modifier.fillMaxSize(), r.posterHeaders)
                if (watched) Icon(Icons.Filled.CheckCircle, "Watched", tint = Palette.watched, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp))
                if (progress != null && progress.duration > 0 && !watched) ProgressLine((progress.position / progress.duration).toFloat(), Modifier.align(Alignment.BottomStart))
            }
            Column(Modifier.padding(12.dp).height(72.dp)) {
                Text(ep.code(), style = MaterialTheme.typography.labelSmall, color = Palette.accent)
                Text(ep.name ?: "Episode ${ep.episode ?: ""}", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                ep.description?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp)) }
            }
        }
        DropdownMenu(menu, onDismissRequest = { menu = false }, modifier = Modifier.freshOkOnly()) {
            if (watched) DropdownMenuItem(text = { Text("Mark as not watched") }, leadingIcon = { Icon(Icons.Filled.Refresh, null) },
                onClick = { menu = false; Library.markUnwatched(api.name, r.url, listOf(ep.data)) })
            else DropdownMenuItem(text = { Text("Mark as watched") }, leadingIcon = { Icon(Icons.Filled.Check, null) },
                onClick = { menu = false; Library.markWatched(api.name, r.url, r.name, r.posterUrl, listOf(ep.data to ep.label)) })
            DropdownMenuItem(text = { Text("Choose source") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.List, null) },
                onClick = { menu = false; Playback.play(api, r, ep, chooseSource = true) })
        }
    }
}
