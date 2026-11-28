package com.horizon.home.cs.ui

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.horizon.home.cs.player.PlayerController
import kotlinx.coroutines.delay

private enum class Sheet { SOURCES, SUBTITLES, AUDIO }

/**
 * The player (ExoPlayer). With the controls hidden: ← → jump 10 s, OK pauses and shows the controls, ↑ ↓ show them
 * (on Live TV they change channel). The controls hold Sources, Subtitles, Audio and Next episode.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun PlayerScreen(screen: Screen.Player) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = remember(screen) { PlayerController(context, screen.api, screen.response, screen.playable, screen.chooseSource) }
    DisposableEffect(c) { onDispose { c.release() } }
    var controls by remember { mutableStateOf(false) }
    var poke by remember { mutableIntStateOf(0) }
    var sheet by remember { mutableStateOf(if (screen.chooseSource) Sheet.SOURCES else null) }
    var osd by remember { mutableStateOf<String?>(null) }
    val rootFocus = remember { FocusRequester() }

    // The controls hide after 5 s without a key.
    LaunchedEffect(controls, poke) { if (controls) { delay(5000); controls = false } }
    LaunchedEffect(osd) { if (osd != null) { delay(1200); osd = null } }
    LaunchedEffect(controls, sheet) { if (!controls && sheet == null) runCatching { rootFocus.requestFocus() } }
    // With "Choose source" off auto-play, the list opens when the first sources are in.
    LaunchedEffect(c.links.isNotEmpty(), c.searching) {
        if (!c.autoPlay && c.current == null && c.links.isNotEmpty() && sheet == null) sheet = Sheet.SOURCES
    }

    fun zap(step: Int): Boolean {
        val ch = screen.channel ?: return false
        val n = LivePlayback.neighbour(screen.channels, ch, step) ?: return false
        LivePlayback.play(scope, n, screen.channels, replace = true)
        return true
    }

    BackHandler {
        when {
            sheet != null -> sheet = null
            controls -> controls = false
            else -> Nav.back()
        }
    }

    // The key handler comes before focusable(): key events reach the handlers above the focused node.
    Box(Modifier.fillMaxSize().background(Color.Black).onPreviewKeyEvent { e ->
        val k = e.nativeKeyEvent
        if (k.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
        if (controls) poke++
        when (k.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> { c.togglePause(); true }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { c.player.play(); true }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> { c.player.pause(); true }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { c.seekBy(30_000); true }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { c.seekBy(-30_000); true }
            KeyEvent.KEYCODE_MEDIA_NEXT -> { c.next?.let { Nav.replace(Screen.Player(c.api, c.response, it)) }; true }
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> zap(-1)
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> zap(1)
            else -> if (controls || sheet != null) false else when (k.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> { if (c.started && !c.isLive) { c.seekBy(-10_000); osd = "− 10 s" }; true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { if (c.started && !c.isLive) { c.seekBy(10_000); osd = "+ 10 s" }; true }
                KeyEvent.KEYCODE_DPAD_UP -> { if (!(c.isLive && zap(-1))) controls = true; true }
                KeyEvent.KEYCODE_DPAD_DOWN -> { if (!(c.isLive && zap(1))) controls = true; true }
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                    if (c.started) c.togglePause(); controls = true; true
                }
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_INFO -> { controls = true; true }
                else -> false
            }
        }
    }.focusRequester(rootFocus).focusable()) {
        AndroidView(factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                setKeepContentOnPlayerReset(true)
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                isFocusable = false
                player = c.player
            }
        }, modifier = Modifier.fillMaxSize(), onRelease = { it.player = null })

        if (c.current == null || (!c.started && c.error == null)) LoadingOverlay(c, screen) { sheet = Sheet.SOURCES }
        if (c.buffering && c.started && c.current != null) Spinner(Modifier.fillMaxSize())
        c.error?.let { msg ->
            Column(Modifier.align(Alignment.Center).widthIn(max = 640.dp).background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(18.dp)).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(msg, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PillButton("Choose another source", Icons.AutoMirrored.Filled.List, compact = true) { sheet = Sheet.SOURCES }
                    PillButton("Back", null, primary = false, compact = true) { Nav.back() }
                }
            }
        }
        osd?.let { Text(it, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.align(Alignment.Center)
            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(14.dp)).padding(horizontal = 22.dp, vertical = 12.dp)) }

        if (controls && sheet == null) Controls(c, screen, onSheet = { sheet = it; controls = false }, poke = { poke++ })
        if (c.ended) NextUp(c)

        when (sheet) {
            Sheet.SOURCES -> SourcesPanel(c) { sheet = null }
            Sheet.SUBTITLES -> TrackSheet("Subtitles", buildList {
                c.subtitleTracks().forEach { t -> add(Triple(t.name, t.id == c.subtitleTrack() && (t.id != -1 || c.selectedSubtitle == null)) { c.setSubtitle(t.id); if (t.id == -1) c.selectedSubtitle = null }) }
                c.subtitles.forEach { s -> add(Triple("${s.lang} (from ${c.api.name})", s.url == c.selectedSubtitle) { c.addSubtitle(s) }) }
            }) { sheet = null }
            Sheet.AUDIO -> TrackSheet("Audio", c.audioTracks().map { t -> Triple(t.name, t.id == c.audioTrack()) { c.setAudio(t.id) } }) { sheet = null }
            null -> {}
        }
    }
}

@Composable
private fun LoadingOverlay(c: PlayerController, screen: Screen.Player, onChoose: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        NetImage(screen.response.backgroundPosterUrl ?: screen.response.posterUrl, Modifier.fillMaxSize().blur(18.dp), screen.response.posterHeaders, placeholder = false)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f)))
        Column(Modifier.align(Alignment.Center).widthIn(max = 720.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(screen.response.name, style = MaterialTheme.typography.displayMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (c.playables.size > 1) Text(screen.playable.label, style = MaterialTheme.typography.titleMedium, color = Palette.muted)
            Spinner(Modifier.padding(8.dp))
            val n = c.links.size
            Text(when {
                c.current != null -> "Starting ${c.current!!.name}…"
                c.searching -> if (n == 0) "Looking for sources in ${c.api.name}…" else "Looking for sources… $n found"
                n == 0 -> c.searchError ?: "No sources found"
                else -> "$n sources found"
            }, style = MaterialTheme.typography.titleSmall, color = Palette.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (n > 0 && c.current == null && c.searching) PillButton("Play now ($n)", Icons.Filled.PlayArrow, compact = true) { c.ranked().firstOrNull()?.let { c.play(it) } }
                if (n > 0) PillButton("Choose source", Icons.AutoMirrored.Filled.List, primary = c.current != null || !c.searching, compact = true) { onChoose() }
                if (n == 0 && !c.searching) PillButton("Back", null, primary = false, compact = true) { Nav.back() }
            }
        }
    }
}

@Composable
private fun Controls(c: PlayerController, screen: Screen.Player, onSheet: (Sheet) -> Unit, poke: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { delay(30); first.requestFocus() } }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(160.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent))))
        Column(Modifier.padding(start = 48.dp, top = 30.dp)) {
            Text(screen.response.name, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = listOfNotNull(screen.playable.label.takeIf { c.playables.size > 1 }, c.current?.name, c.measured).joinToString("  ·  ")
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
            .padding(start = 48.dp, end = 48.dp, top = 60.dp, bottom = 34.dp)) {
            if (c.isLive) Row(verticalAlignment = Alignment.CenterVertically) {
                Text("● LIVE", color = Palette.live, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            } else SeekBar(c, poke)
            Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                BarButton(if (c.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (c.playing) "Pause" else "Play", Modifier.focusRequester(first)) { c.togglePause() }
                if (!c.isLive) {
                    BarButton(Icons.Filled.Replay10, "Back 10 s") { c.seekBy(-10_000) }
                    BarButton(Icons.Filled.Forward10, "Forward 10 s") { c.seekBy(10_000) }
                }
                BarButton(Icons.AutoMirrored.Filled.List, "Sources (${c.links.size})") { onSheet(Sheet.SOURCES) }
                BarButton(Icons.Filled.ClosedCaption, "Subtitles") { onSheet(Sheet.SUBTITLES) }
                BarButton(Icons.Filled.Audiotrack, "Audio") { onSheet(Sheet.AUDIO) }
                c.next?.let { n -> BarButton(Icons.Filled.SkipNext, "Next: ${n.label}") { Nav.replace(Screen.Player(c.api, c.response, n)) } }
            }
        }
    }
}

/** The position: ← → on it move 10 s. */
@Composable
private fun SeekBar(c: PlayerController, poke: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(clock(c.time / 1000.0), style = MaterialTheme.typography.labelMedium)
        Box(Modifier.weight(1f).padding(horizontal = 14.dp).height(22.dp)
            .onPreviewKeyEvent { e ->
                val k = e.nativeKeyEvent
                if (k.action != KeyEvent.ACTION_DOWN) false else when (k.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> { c.seekBy(-10_000); poke(); true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { c.seekBy(10_000); poke(); true }
                    else -> false
                }
            }.onFocusChanged { focused = it.isFocused }.focusable(), contentAlignment = Alignment.CenterStart) {
            val p = if (c.length > 0) c.time.toFloat() / c.length else 0f
            Box(Modifier.fillMaxWidth().height(if (focused) 6.dp else 4.dp).background(Color.White.copy(alpha = 0.25f), RoundedCornerShape(3.dp))) {
                Box(Modifier.fillMaxWidth(p.coerceIn(0f, 1f)).fillMaxHeight().background(Palette.accent, RoundedCornerShape(3.dp)))
            }
        }
        Text(if (c.length > 0) clock(c.length / 1000.0) else "--:--", style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun BarButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.card(RoundedCornerShape(50), focusScale = 1.05f, onClick = onClick).background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(50))
        .padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, modifier = Modifier.padding(start = 8.dp).widthIn(max = 220.dp), overflow = TextOverflow.Ellipsis)
    }
}

/** At the end: the next episode starts in 10 s (OK now, Back to stay). */
@Composable
private fun NextUp(c: PlayerController) {
    val next = c.next
    var left by remember { mutableIntStateOf(10) }
    LaunchedEffect(Unit) {
        if (next == null) { delay(1500); Nav.back(); return@LaunchedEffect }
        while (left > 0) { delay(1000); left-- }
        Nav.replace(Screen.Player(c.api, c.response, next))
    }
    if (next == null) return
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(Modifier.fillMaxSize().padding(48.dp), contentAlignment = Alignment.BottomEnd) {
        Column(Modifier.width(380.dp).background(Palette.surface, RoundedCornerShape(16.dp)).border(1.dp, Palette.outline, RoundedCornerShape(16.dp)).padding(18.dp)) {
            Text("Next episode in $left s", style = MaterialTheme.typography.labelMedium, color = Palette.accent)
            Text(next.label, style = MaterialTheme.typography.titleMedium, maxLines = 2, modifier = Modifier.padding(vertical = 8.dp))
            PillButton("Play now", Icons.Filled.SkipNext, Modifier.focusRequester(focus), compact = true) { Nav.replace(Screen.Player(c.api, c.response, next)) }
        }
    }
}

@Composable
private fun TrackSheet(title: String, rows: List<Triple<String, Boolean, () -> Unit>>, onClose: () -> Unit) {
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { delay(30); first.requestFocus() } }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)), contentAlignment = Alignment.CenterEnd) {
        Column(Modifier.fillMaxHeight().width(420.dp).background(Palette.surface.copy(alpha = 0.97f)).padding(24.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 14.dp))
            if (rows.isEmpty()) Text("Nothing to choose for this source yet.", style = MaterialTheme.typography.bodyMedium)
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(rows.size) { i ->
                    val (name, on, pick) = rows[i]
                    Row(Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(first) else Modifier)
                        .card(RoundedCornerShape(12.dp), focusScale = 1.02f) { pick(); onClose() }
                        .background(if (on) Palette.accent.copy(alpha = 0.2f) else Palette.surfaceHigh, RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        if (on) Icon(Icons.Filled.Check, null, tint = Palette.accent)
                    }
                }
            }
        }
    }
}
