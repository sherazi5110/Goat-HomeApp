package com.goat.home.cs.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.goat.home.cs.Settings
import com.goat.home.cs.player.PlayerController
import com.goat.home.cs.player.SubtitleStyle
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs

private enum class Sheet(val title: String) {
    SOURCES("Sources"), SUBTITLES("Subtitles"), SUB_STYLE("Subtitle style"), AUDIO("Audio"), BOOST("Volume boost"),
    SPEED("Speed"), QUALITY("Quality")
}

fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * The player (Stream Goat's, on ExoPlayer). Remote: OK pauses and shows the controls, ← → jump 10 s, ↑ ↓ show the
 * controls (on Live TV they change channel). Touch: tap shows or hides the controls, double-tap a side jumps 10 s,
 * swipe up/down on the left for brightness and on the right for volume, pinch to zoom; the lock stops touches.
 * A mouse click shows or hides the controls.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun PlayerScreen(screen: Screen.Player) {
    val context = LocalContext.current
    val activity = remember { context.findActivity() }
    val scope = rememberCoroutineScope()
    val c = remember(screen) { PlayerController(context, screen.api, screen.response, screen.playable, screen.chooseSource) }
    DisposableEffect(c) { onDispose { c.release() } }
    var controls by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var poke by remember { mutableIntStateOf(0) }
    var sheet by remember(screen) { mutableStateOf(if (screen.chooseSource) Sheet.SOURCES else null) }
    var pinch by remember { mutableFloatStateOf(1f) }
    var osd by remember { mutableStateOf<String?>(null) }
    var styleVersion by remember { mutableIntStateOf(0) }
    val rootFocus = remember { FocusRequester() }

    fun zap(step: Int): Boolean {
        val ch = screen.channel ?: return false
        val n = LivePlayback.neighbour(screen.channels, ch, step) ?: return false
        LivePlayback.play(scope, n, screen.channels, replace = true)
        return true
    }
    val playNext: () -> Unit = { c.next?.let { Nav.replace(Screen.Player(c.api, c.response, it)) } }

    // Next-episode countdown: 20 s before the end (Settings → Player → Play the next episode).
    val countdownAt = c.countdownStart()
    val inCountdown = Settings.autoPlayNext && countdownAt != null && c.started && c.time >= countdownAt && !c.ended
    var countdownLeft by remember(c) { mutableIntStateOf(-1) }
    var countdownCancelled by remember(c) { mutableStateOf(false) }
    LaunchedEffect(inCountdown, countdownCancelled) {
        if (!inCountdown || countdownCancelled) { countdownLeft = -1; return@LaunchedEffect }
        for (n in 10 downTo 1) { countdownLeft = n; delay(1000) }
        playNext()
    }
    // The end: the next episode (if on), else back to the title page.
    LaunchedEffect(c.ended) {
        if (!c.ended) return@LaunchedEffect
        val next = c.next
        if (next != null && Settings.autoPlayNext && !countdownCancelled) playNext() else { delay(800); Nav.back() }
    }

    // Pause when Goat Home goes to the background.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) { c.pause(); c.save() } }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            activity?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = -1f } }
        }
    }

    LaunchedEffect(controls, poke, c.playing, sheet) {
        if (controls && c.playing && sheet == null) { delay(5000); controls = false }
    }
    LaunchedEffect(osd) { if (osd != null) { delay(1200); osd = null } }
    LaunchedEffect(controls, sheet) { if (!controls && sheet == null) runCatching { rootFocus.requestFocus() } }
    // With "Start the best source by itself" off, the list opens as soon as sources come in.
    LaunchedEffect(c.links.isNotEmpty()) {
        if (!c.autoPlay && c.current == null && c.links.isNotEmpty() && sheet == null && screen.channel == null) sheet = Sheet.SOURCES
    }

    BackHandler {
        when {
            sheet != null -> sheet = null
            countdownLeft > 0 -> countdownCancelled = true
            controls && c.started -> controls = false
            else -> Nav.back()
        }
    }

    // The key handler comes before focusable(): key events reach the handlers above the focused node.
    Box(Modifier.fillMaxSize().background(Color.Black).onPreviewKeyEvent { e ->
        val k = e.nativeKeyEvent
        if (k.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
        poke++
        when (k.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> { c.togglePause(); true }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { c.resume(); true }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> { c.pause(); true }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { c.seekBy(30_000); true }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { c.seekBy(-30_000); true }
            KeyEvent.KEYCODE_MEDIA_NEXT -> { playNext(); true }
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> zap(-1)
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> zap(1)
            else -> if (controls || sheet != null) false else when (k.keyCode) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                    if (countdownLeft > 0) playNext() else { if (c.started) c.togglePause(); controls = true }; true
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> { if (c.started && !c.isLive) { c.seekBy(-10_000); osd = "− 10 s" }; true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { if (c.started && !c.isLive) { c.seekBy(10_000); osd = "+ 10 s" }; true }
                KeyEvent.KEYCODE_DPAD_UP -> { if (!(c.isLive && zap(-1))) controls = true; true }
                KeyEvent.KEYCODE_DPAD_DOWN -> { if (!(c.isLive && zap(1))) controls = true; true }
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
                isFocusable = false
                player = c.player
            }
        }, update = { v ->
            styleVersion.let { v.subtitleView?.let { SubtitleStyle.apply(it) } }
            v.resizeMode = when (c.zoom) {
                "FILL" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                "STRETCH" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            }
        }, modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = pinch, scaleY = pinch), onRelease = { it.player = null })

        if (!c.started) {
            LoadingOverlay(c, screen) { c.stopAutoPlay(); sheet = Sheet.SOURCES }
        } else {
            Gestures(locked, onTap = { controls = !controls; poke++ }, onSeek = { c.seekBy(it); poke++ },
                onPinch = { pinch = (pinch * it).coerceIn(1f, 4f) })
            if (c.buffering && c.error == null) Spinner(Modifier.fillMaxSize())
            if (locked) {
                AnimatedVisibility(controls, Modifier.align(Alignment.TopEnd), enter = fadeIn(), exit = fadeOut()) {
                    RoundIcon(Icons.Filled.Lock, "Unlock", Modifier.padding(24.dp)) { locked = false; poke++ }
                }
            } else AnimatedVisibility(controls, enter = fadeIn(), exit = fadeOut()) {
                Controls(c, screen, sheetOpen = sheet != null, onSheet = { sheet = it }, onLock = { locked = true; poke++ }, poke = { poke++ })
            }
            if (countdownLeft > 0) NextEpisodeCard(c, countdownLeft, Modifier.align(Alignment.BottomEnd).padding(end = 36.dp, bottom = 120.dp),
                onPlay = playNext, onCancel = { countdownCancelled = true })
        }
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

        sheet?.let { s ->
            if (s == Sheet.SOURCES) SourcesPanel(c) { sheet = null }
            else SheetPanel(s, c, Modifier.align(Alignment.CenterEnd), onOpen = { sheet = it }, onStyle = { styleVersion++ }) { sheet = null }
        }
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, label: String, modifier: Modifier = Modifier, size: Int = 44, onClick: () -> Unit) {
    Box(modifier.size(size.dp).card(CircleShape, onClick = onClick).background(Color.Black.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size((size * 0.55).dp))
    }
}

@Composable
private fun Controls(c: PlayerController, screen: Screen.Player, sheetOpen: Boolean, onSheet: (Sheet) -> Unit, onLock: () -> Unit, poke: () -> Unit) {
    val playFocus = remember { FocusRequester() }
    val inputMode = androidx.compose.ui.platform.LocalInputModeManager.current.inputMode
    LaunchedEffect(Unit) {
        if (!sheetOpen && inputMode == androidx.compose.ui.input.InputMode.Keyboard) { delay(80); runCatching { playFocus.requestFocus() } }
    }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(15_000) } }
    val timeFormat = remember { DateFormat.getTimeInstance(DateFormat.SHORT) }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.7f), 0.3f to Color.Transparent, 0.65f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f)))) {
        // Top: back, title, lock, clock.
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back") { Nav.back() }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(c.response.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(screen.playable.label.takeIf { c.playables.size > 1 }, c.current?.name, c.measured?.let { "actual $it" }).joinToString(" · ")
                if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            RoundIcon(Icons.Filled.LockOpen, "Lock touch") { onLock() }
            val ends = if (c.length > 0 && !c.isLive) " · ends ${timeFormat.format(Date(now + ((c.length - c.time) / c.speed).toLong()))}" else ""
            Text(timeFormat.format(Date(now)) + ends, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 12.dp))
        }
        // Middle: −10 · play/pause · +10
        Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(48.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!c.isLive) RoundIcon(Icons.Filled.Replay10, "Back 10 seconds", size = 56) { c.seekBy(-10_000); poke() }
            RoundIcon(if (c.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play/pause", Modifier.focusRequester(playFocus), size = 76) { c.togglePause(); poke() }
            if (!c.isLive) RoundIcon(Icons.Filled.Forward10, "Forward 10 seconds", size = 56) { c.seekBy(10_000); poke() }
        }
        // Bottom: seek bar and the menus.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 28.dp, vertical = 14.dp)) {
            if (c.isLive) Text("● LIVE", color = Palette.live, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(bottom = 6.dp))
            else Row(verticalAlignment = Alignment.CenterVertically) {
                Text(clock(c.time / 1000.0), style = MaterialTheme.typography.titleSmall)
                var dragging by remember { mutableStateOf<Float?>(null) }
                val focusManager = LocalFocusManager.current
                Slider(
                    value = dragging ?: if (c.length > 0) c.time.toFloat() / c.length else 0f,
                    onValueChange = { dragging = it; poke() },
                    onValueChangeFinished = { dragging?.let { c.seekTo((it * c.length).toLong()) }; dragging = null },
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Palette.accent, inactiveTrackColor = Color.White.copy(alpha = 0.3f)),
                    // Remote: ←/→ seek 10 s, ↑/↓ leave the bar.
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp).onPreviewKeyEvent { e ->
                        val down = e.nativeKeyEvent.action == KeyEvent.ACTION_DOWN
                        when (e.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_LEFT -> { if (down) { c.seekBy(-10_000); poke() }; true }
                            KeyEvent.KEYCODE_DPAD_RIGHT -> { if (down) { c.seekBy(10_000); poke() }; true }
                            KeyEvent.KEYCODE_DPAD_UP -> { if (down) focusManager.moveFocus(FocusDirection.Up); true }
                            KeyEvent.KEYCODE_DPAD_DOWN -> { if (down) focusManager.moveFocus(FocusDirection.Down); true }
                            else -> false
                        }
                    },
                )
                Text(clock(c.length / 1000.0), style = MaterialTheme.typography.titleSmall)
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BarButton(Icons.AutoMirrored.Filled.List, "Sources (${c.links.size})") { onSheet(Sheet.SOURCES) }
                BarButton(Icons.Filled.ClosedCaption, "Subtitles") { onSheet(Sheet.SUBTITLES) }
                BarButton(Icons.Filled.Translate, "Audio") { onSheet(Sheet.AUDIO) }
                if (c.qualities().size > 1) BarButton(Icons.Filled.HighQuality, c.qualityLabel) { onSheet(Sheet.QUALITY) }
                BarButton(Icons.Filled.Speed, "${c.speed}×") { onSheet(Sheet.SPEED) }
                BarButton(Icons.Filled.AspectRatio, c.zoomLabel) { c.cycleZoom(); poke() }
                c.next?.let { n -> BarButton(Icons.Filled.SkipNext, "Next: ${n.label}") { Nav.replace(Screen.Player(c.api, c.response, n)) } }
            }
        }
    }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.card(RoundedCornerShape(8.dp), onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false)
    }
}

/** "Next episode in N s" with Play now / Cancel. OK on the remote plays, Back cancels. */
@Composable
private fun NextEpisodeCard(c: PlayerController, left: Int, modifier: Modifier, onPlay: () -> Unit, onCancel: () -> Unit) {
    val next = c.next ?: return
    Column(modifier.widthIn(max = 360.dp).background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(14.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("NEXT EPISODE", style = MaterialTheme.typography.labelMedium, color = Palette.muted)
        Text(listOfNotNull(next.label, next.name?.takeIf { it != next.label }).joinToString(" · "),
            style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text("Starts in $left s", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Play now", Icons.Filled.PlayArrow, compact = true, onClick = onPlay)
            PillButton("Cancel", null, primary = false, compact = true, onClick = onCancel)
        }
    }
}

/** Taps, swipes and pinch: tap shows/hides the controls, double-tap ±10 s, left side brightness, right side volume. */
@Composable
private fun Gestures(locked: Boolean, onTap: () -> Unit, onSeek: (Long) -> Unit, onPinch: (Float) -> Unit) {
    val context = LocalContext.current
    val activity = remember { context.findActivity() }
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var indicator by remember { mutableStateOf<Pair<Boolean, Float>?>(null) }
    var seekFlash by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(indicator) { if (indicator != null) { delay(900); indicator = null } }
    LaunchedEffect(seekFlash) { if (seekFlash != null) { delay(600); seekFlash = null } }

    Box(Modifier.fillMaxSize()
        .pointerInput(locked) {
            detectTapGestures(
                onTap = { onTap() },
                onDoubleTap = { p -> if (!locked) { val ms = if (p.x < size.width / 2) -10_000L else 10_000L; onSeek(ms); seekFlash = ms } },
            )
        }
        .pointerInput(locked) {
            if (locked) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val left = down.position.x < size.width / 2
                var mode = 0
                var total = 0f
                var level = if (left) activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0 } ?: 0.5f
                else audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                do {
                    val event = awaitPointerEvent()
                    if (event.changes.size >= 2) {
                        mode = 2
                        onPinch(event.calculateZoom())
                        event.changes.forEach { it.consume() }
                    } else if (mode != 2) {
                        val ch = event.changes.first()
                        val dy = ch.position.y - ch.previousPosition.y
                        total += dy
                        if (mode == 0 && abs(total) > viewConfiguration.touchSlop * 2) mode = 1
                        if (mode == 1) {
                            level = (level - dy / (size.height * 0.8f)).coerceIn(0f, 1f)
                            if (left) activity?.window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = level.coerceAtLeast(0.01f) } }
                            else {
                                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                audio.setStreamVolume(AudioManager.STREAM_MUSIC, (level * max).toInt(), 0)
                            }
                            indicator = left to level
                            ch.consume()
                        }
                    }
                } while (event.changes.any { it.pressed })
            }
        }
    ) {
        indicator?.let { (bright, level) ->
            Column(Modifier.align(if (bright) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 48.dp)
                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp)).padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(if (bright) Icons.Filled.Brightness6 else Icons.AutoMirrored.Filled.VolumeUp, null, tint = Color.White)
                Box(Modifier.padding(top = 8.dp).width(4.dp).height(110.dp).background(Color.White.copy(alpha = 0.3f), RoundedCornerShape(2.dp))) {
                    Box(Modifier.align(Alignment.BottomCenter).width(4.dp).fillMaxHeight(level).background(Color.White, RoundedCornerShape(2.dp)))
                }
            }
        }
        seekFlash?.let { ms ->
            Text(if (ms < 0) "−10 s" else "+10 s", style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.align(if (ms < 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 96.dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape).padding(18.dp))
        }
    }
}

/** Before playback: artwork, how many sources were found, and Play now / Next source / Choose source / Cancel. */
@Composable
private fun LoadingOverlay(c: PlayerController, screen: Screen.Player, onChoose: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        NetImage(screen.response.backgroundPosterUrl ?: screen.response.posterUrl, Modifier.fillMaxSize().blur(18.dp), screen.response.posterHeaders, placeholder = false)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)))
        Column(Modifier.align(Alignment.Center).widthIn(max = 620.dp).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(screen.response.name, style = MaterialTheme.typography.displayMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (c.playables.size > 1) screen.playable.label else c.api.name, style = MaterialTheme.typography.titleMedium, color = Palette.muted, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(24.dp))
            val status = when {
                c.current != null -> "Starting ${c.current!!.name}…"
                c.searching -> "Looking for sources in ${c.api.name}…"
                c.links.isEmpty() -> c.searchError ?: "No sources found"
                else -> "Pick a source"
            }
            Row(Modifier.fillMaxWidth()) {
                Text(status, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text("${c.links.size} SOURCE${if (c.links.size == 1) "" else "S"}", style = MaterialTheme.typography.labelMedium, color = Palette.muted)
            }
            if (c.searching || c.current != null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 10.dp), color = Palette.accent, trackColor = Color.White.copy(alpha = 0.15f))
            else Spacer(Modifier.height(24.dp))
            val first = remember { FocusRequester() }
            LaunchedEffect(Unit) { delay(100); runCatching { first.requestFocus() } }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 12.dp)) {
                if (c.current != null || c.links.isNotEmpty()) {
                    val starting = c.current != null
                    PillButton(if (starting) "Next source" else if (c.searching) "Play now (${c.links.size})" else "Play now",
                        if (starting) Icons.Filled.SkipNext else Icons.Filled.PlayArrow, Modifier.focusRequester(first)) {
                        if (c.current != null) c.nextSource() else c.ranked().firstOrNull()?.let { c.play(it) }
                    }
                }
                if (c.links.isNotEmpty()) PillButton("Choose source", Icons.AutoMirrored.Filled.List, primary = false) { onChoose() }
                PillButton("Cancel", null, primary = false, modifier = if (c.current == null && c.links.isEmpty()) Modifier.focusRequester(first) else Modifier) { Nav.back() }
            }
        }
    }
}

@Composable
private fun SheetPanel(sheet: Sheet, c: PlayerController, modifier: Modifier, onOpen: (Sheet) -> Unit, onStyle: () -> Unit, onClose: () -> Unit) {
    data class Option(val label: String, val detail: String?, val selected: Boolean, val action: () -> Unit)
    var version by remember { mutableIntStateOf(0) }
    fun style(change: () -> Unit) { change(); onStyle(); version++ }
    val options: List<Option> = remember(sheet, version, c.subtitles.size, c.selectedSubtitle, c.quality, c.speed, c.boost) {
        when (sheet) {
            Sheet.SOURCES -> emptyList()
            Sheet.SUBTITLES -> buildList {
                val current = c.subtitleTrack()
                add(Option("Off", null, current == -1 && c.selectedSubtitle == null) { c.setSubtitle(-1); c.selectedSubtitle = null; onClose() })
                c.subtitleTracks().filter { it.id != -1 }.forEach { t -> add(Option(t.name, "In the video", t.id == current && c.selectedSubtitle == null) { c.setSubtitle(t.id); onClose() }) }
                c.subtitles.forEach { s -> add(Option(s.lang, "From ${c.api.name}", s.url == c.selectedSubtitle) { c.addSubtitle(s); onClose() }) }
                add(Option("Subtitle style", "Size, colour, font, outline, background, position", false) { onOpen(Sheet.SUB_STYLE) })
            }
            Sheet.SUB_STYLE -> buildList {
                val s = Settings
                fun <T> next(list: List<Pair<T, String>>, v: T): T = list[(list.indexOfFirst { it.first == v } + 1) % list.size].first
                add(Option("Size: " + SubtitleStyle.label(SubtitleStyle.sizes, s.subtitleSize), null, false) { style { s.subtitleSize = next(SubtitleStyle.sizes, s.subtitleSize) } })
                add(Option("Colour: " + SubtitleStyle.label(SubtitleStyle.colors, s.subtitleColor), null, false) { style { s.subtitleColor = next(SubtitleStyle.colors, s.subtitleColor) } })
                add(Option("Font: " + SubtitleStyle.label(SubtitleStyle.fonts, s.subtitleFont), null, false) { style { s.subtitleFont = next(SubtitleStyle.fonts, s.subtitleFont) } })
                add(Option("Bold: " + (if (s.subtitleBold) "On" else "Off"), null, s.subtitleBold) { style { s.subtitleBold = !s.subtitleBold } })
                add(Option("Edge: " + SubtitleStyle.label(SubtitleStyle.edges, s.subtitleEdge), null, false) { style { s.subtitleEdge = next(SubtitleStyle.edges, s.subtitleEdge) } })
                add(Option("Background: " + (if (s.subtitleBackground) SubtitleStyle.opacities.firstOrNull { it.first == s.subtitleBackgroundOpacity }?.second ?: "On" else "Off"), null, s.subtitleBackground) {
                    style {
                        if (!s.subtitleBackground) { s.subtitleBackground = true; s.subtitleBackgroundOpacity = 30 }
                        else if (s.subtitleBackgroundOpacity >= 85) s.subtitleBackground = false
                        else s.subtitleBackgroundOpacity = next(SubtitleStyle.opacities, s.subtitleBackgroundOpacity)
                    }
                })
                add(Option("Position: " + (SubtitleStyle.heights.firstOrNull { it.first == s.subtitleHeight }?.second ?: "Bottom"), null, false) {
                    style { s.subtitleHeight = next(SubtitleStyle.heights, s.subtitleHeight) }
                })
            }
            Sheet.AUDIO -> c.audioTracks().filter { it.id != -1 }.map { t -> Option(t.name, null, t.id == c.audioTrack()) { c.setAudio(t.id); onClose() } } +
                Option("Volume boost: ${c.boost}%", "Louder than the device's maximum, for quiet streams", c.boost > 100) { onOpen(Sheet.BOOST) }
            Sheet.BOOST -> listOf(100, 125, 150, 175, 200).map { v -> Option("$v%", if (v == 100) "Normal" else "Louder (may distort)", v == c.boost) { c.changeBoost(v); onClose() } }
            Sheet.SPEED -> listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f).map { r -> Option("$r×", if (r == 1f) "Normal" else null, r == c.speed) { c.setRate(r); onClose() } }
            Sheet.QUALITY -> listOf(Option("Auto", "Changes with your connection", c.quality == -1) { c.pickQuality(-1); onClose() }) +
                c.qualities().map { q -> Option(q.name, null, q.id == c.quality) { c.pickQuality(q.id); onClose() } }
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).pointerInput(Unit) { detectTapGestures { onClose() } })
    val first = remember(sheet) { FocusRequester() }
    val chosen = remember(sheet) { options.indexOfFirst { it.selected }.coerceAtLeast(0) }
    LaunchedEffect(sheet) { delay(30); runCatching { first.requestFocus() } }
    Column(modifier.fillMaxHeight().width(360.dp).background(Palette.surface.copy(alpha = 0.97f), RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp))
        .pointerInput(Unit) { detectTapGestures { } }.padding(vertical = 16.dp)) {
        Text(sheet.title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        if (options.isEmpty()) Text("Nothing to choose here yet", style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(20.dp).focusRequester(first).focusable())
        LazyColumn(contentPadding = PaddingValues(horizontal = 8.dp)) {
            items(options.size) { i ->
                val o = options[i]
                Row(Modifier.fillMaxWidth().then(if (i == chosen.coerceAtMost(options.size - 1)) Modifier.focusRequester(first) else Modifier)
                    .card(RoundedCornerShape(8.dp), focusScale = 1.02f, onClick = o.action)
                    .padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(o.label, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        o.detail?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                    if (o.selected) Icon(Icons.Filled.Check, null, tint = Palette.accent)
                }
            }
        }
    }
}
