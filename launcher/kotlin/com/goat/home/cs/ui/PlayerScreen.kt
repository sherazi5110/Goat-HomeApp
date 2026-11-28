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
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.ScreenRotation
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
import androidx.compose.runtime.key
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
    SPEED("Speed"), QUALITY("Quality"), ENGINE("Player engine"), ONLINE("Online subtitles"), TRANSLATE("Translate subtitles")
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
    // The panel opened last: when it closes, the remote's selection goes back to its button.
    var lastSheet by remember { mutableStateOf<Sheet?>(null) }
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
    fun closeSheet() { sheet = null; if (c.started) { controls = true; poke++ } }
    // With "Start the best source by itself" off, the list opens as soon as sources come in.
    LaunchedEffect(c.links.isNotEmpty()) {
        if (!c.autoPlay && c.current == null && c.links.isNotEmpty() && sheet == null && screen.channel == null) sheet = Sheet.SOURCES
    }

    BackHandler {
        when {
            sheet != null -> closeSheet()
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
                    when {
                        countdownLeft > 0 -> playNext()
                        c.activeSegment != null -> c.skipSegment()
                        else -> { if (c.started) c.togglePause(); controls = true }
                    }
                    true
                }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (c.started && !c.isLive) {
                        // Held: faster the longer it's held.
                        val step = seekStep(k.repeatCount)
                        val back = k.keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                        c.seekBy(if (back) -step else step)
                        osd = (if (back) "− " else "+ ") + (if (step >= 60_000) "${step / 60_000} min" else "${step / 1000} s") + "   " + clock(c.time / 1000.0)
                    }
                    true
                }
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
            } else AnimatedVisibility(controls && !inPip(), enter = fadeIn(), exit = fadeOut()) {
                Controls(c, screen, sheetOpen = sheet != null, focusOn = lastSheet,
                    onSheet = { sheet = it; lastSheet = it; controls = false }, onLock = { locked = true; poke++ }, poke = { poke++ })
            }
            val seg = c.activeSegment
            if (countdownLeft > 0) NextEpisodeCard(c, countdownLeft, Modifier.align(Alignment.BottomEnd).padding(end = 36.dp, bottom = 120.dp),
                onPlay = playNext, onCancel = { countdownCancelled = true })
            else if (seg != null && !locked) PillButton(seg.kind.label + (if (!controls) "  (OK)" else ""), Icons.Filled.SkipNext,
                Modifier.align(Alignment.BottomEnd).padding(end = 36.dp, bottom = 120.dp), primary = false) { c.skipSegment() }
            if (c.slowWarning && c.error == null) {
                Row(Modifier.align(Alignment.TopCenter).padding(top = 80.dp).widthIn(max = 680.dp)
                    .background(Color.Black.copy(alpha = 0.82f), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your internet seems too slow for this video. A lower quality or another source will play smoother.",
                        style = MaterialTheme.typography.bodyMedium, color = Color.White, modifier = Modifier.weight(1f))
                    if (c.qualities().size > 1) PillButton("Lower quality", null, primary = false, compact = true) { c.slowWarning = false; sheet = Sheet.QUALITY }
                    PillButton("Sources", null, primary = false, compact = true) { c.slowWarning = false; sheet = Sheet.SOURCES }
                    PillButton("OK", null, primary = false, compact = true) { c.slowWarning = false }
                }
            }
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
            if (s == Sheet.SOURCES) SourcesPanel(c) { closeSheet() }
            else if (s == Sheet.SUB_STYLE) SubtitleStylePanel(c, Modifier.align(Alignment.CenterEnd), onStyle = { styleVersion++ }) { closeSheet() }
            else SheetPanel(s, c, Modifier.align(Alignment.CenterEnd), onOpen = { sheet = it }, onStyle = { styleVersion++ }) { closeSheet() }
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
private fun Controls(c: PlayerController, screen: Screen.Player, sheetOpen: Boolean, focusOn: Sheet?, onSheet: (Sheet) -> Unit, onLock: () -> Unit, poke: () -> Unit) {
    val playFocus = remember { FocusRequester() }
    val buttons = remember { Sheet.entries.associateWith { FocusRequester() } }
    // The remote always lands on something: Play/pause, or the button of the panel that just closed.
    LaunchedEffect(Unit) {
        if (sheetOpen) return@LaunchedEffect
        delay(80)
        val target = focusOn?.let { buttons[it] } ?: playFocus
        runCatching { target.requestFocus() }.onFailure { runCatching { playFocus.requestFocus() } }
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
            val ctx = LocalContext.current
            // Rotation: landscape, portrait (vertical videos) or as the device is held.
            RoundIcon(Icons.Filled.ScreenRotation, "Rotate") {
                val a = ctx.findActivity()
                val next = when (a?.requestedOrientation) {
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE ->
                        android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER
                    else -> android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }
                a?.requestedOrientation = next
                com.goat.home.cs.App.toast(when (next) {
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT -> "Portrait"
                    android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_USER -> "Rotates with the device"
                    else -> "Landscape"
                })
                poke()
            }
            // Picture in picture: the video keeps playing in a small window.
            if (ctx.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
                RoundIcon(Icons.Filled.PictureInPictureAlt, "Picture in picture", Modifier.padding(start = 8.dp)) {
                    runCatching {
                        ctx.findActivity()?.enterPictureInPictureMode(android.app.PictureInPictureParams.Builder()
                            .setAspectRatio(android.util.Rational(16, 9)).build())
                    }.onFailure { com.goat.home.cs.App.toast("Picture in picture isn't available here") }
                }
            }
            Spacer(Modifier.width(8.dp))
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
                    // Remote: ←/→ seek (faster while held), ↑/↓ leave the bar.
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp).onPreviewKeyEvent { e ->
                        val down = e.nativeKeyEvent.action == KeyEvent.ACTION_DOWN
                        val step = seekStep(e.nativeKeyEvent.repeatCount)
                        when (e.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_LEFT -> { if (down) { c.seekBy(-step); poke() }; true }
                            KeyEvent.KEYCODE_DPAD_RIGHT -> { if (down) { c.seekBy(step); poke() }; true }
                            KeyEvent.KEYCODE_DPAD_UP -> { if (down) focusManager.moveFocus(FocusDirection.Up); true }
                            KeyEvent.KEYCODE_DPAD_DOWN -> { if (down) focusManager.moveFocus(FocusDirection.Down); true }
                            else -> false
                        }
                    },
                )
                Text(clock(c.length / 1000.0), style = MaterialTheme.typography.titleSmall)
            }
            // Spread across the screen; on a narrow screen the row scrolls instead of squeezing.
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                val narrow = maxWidth < 760.dp
                Row(Modifier.fillMaxWidth().then(if (narrow) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
                    horizontalArrangement = if (narrow) Arrangement.spacedBy(2.dp) else Arrangement.SpaceBetween) {
                    BarButton(Icons.AutoMirrored.Filled.List, "Sources", Modifier.focusRequester(buttons.getValue(Sheet.SOURCES))) { onSheet(Sheet.SOURCES) }
                    BarButton(Icons.Filled.ClosedCaption, "Subtitles", Modifier.focusRequester(buttons.getValue(Sheet.SUBTITLES))) { onSheet(Sheet.SUBTITLES) }
                    BarButton(Icons.Filled.Translate, "Audio", Modifier.focusRequester(buttons.getValue(Sheet.AUDIO))) { onSheet(Sheet.AUDIO) }
                    BarButton(Icons.Filled.HighQuality, c.qualityLabel, Modifier.focusRequester(buttons.getValue(Sheet.QUALITY))) { onSheet(Sheet.QUALITY) }
                    BarButton(Icons.Filled.Memory, "ExoPlayer", Modifier.focusRequester(buttons.getValue(Sheet.ENGINE))) { onSheet(Sheet.ENGINE) }
                    BarButton(Icons.Filled.Speed, "${c.speed}×", Modifier.focusRequester(buttons.getValue(Sheet.SPEED))) { onSheet(Sheet.SPEED) }
                    BarButton(Icons.Filled.AspectRatio, c.zoomLabel) { c.cycleZoom(); poke() }
                    c.next?.let { n -> BarButton(Icons.Filled.SkipNext, "Next episode") { Nav.replace(Screen.Player(c.api, c.response, n)) } }
                }
            }
        }
    }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.card(RoundedCornerShape(8.dp), onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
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
    // Online subtitles: searched when the panel opens, the preferred languages first.
    var online by remember(sheet) { mutableStateOf<List<com.goat.home.cs.OnlineSubtitles.Result>?>(null) }
    var onlineError by remember(sheet) { mutableStateOf<String?>(null) }
    if (sheet == Sheet.ONLINE) LaunchedEffect(Unit) {
        runCatching {
            com.goat.home.cs.OnlineSubtitles.search(com.goat.home.cs.OnlineSubtitles.query(c.response, c.playable.season, c.playable.episode))
        }.onSuccess { list ->
            val wanted = Settings.subtitleLanguage
            online = list.sortedBy { r -> if (wanted.isNotBlank() && com.goat.home.cs.OnlineSubtitles.matches(r.language, wanted)) 0 else 1 }
        }.onFailure { onlineError = it.message ?: it.toString(); online = emptyList() }
    }
    fun style(change: () -> Unit) { change(); onStyle(); version++ }
    val options: List<Option> = remember(sheet, version, c.subtitles.size, c.selectedSubtitle, c.quality, c.speed, c.boost, online, c.addedFiles.size, c.translating) {
        when (sheet) {
            Sheet.SOURCES -> emptyList()
            Sheet.SUBTITLES -> buildList {
                val current = c.subtitleTrack()
                add(Option("Off", null, current == -1 && c.selectedSubtitle == null) { c.subtitlesOff(); onClose() })
                c.subtitleTracks().filter { it.id != -1 }.forEach { t ->
                    add(Option(t.name, "In the video", t.id == current && c.selectedSubtitle == null) { c.setSubtitle(t.id); onClose() })
                }
                c.subtitles.forEach { s -> add(Option(s.lang, "From ${c.api.name}", s.url == c.selectedSubtitle) { c.addSubtitle(s); onClose() }) }
                c.addedFiles.forEach { (f, name) -> add(Option(name, if ("→" in name) "Translated" else "Online", f.absolutePath == c.selectedSubtitle) { c.selectFile(f); onClose() }) }
                add(Option("Subtitle style", "Size, colour, font, outline, background, position, clean-up", false) { onOpen(Sheet.SUB_STYLE) })
                if (!c.isLive) add(Option("Search online…", "OpenSubtitles, no account", false) { onOpen(Sheet.ONLINE) })
                if (c.translateSourceName() != null) add(Option("Translate subtitles to…",
                    c.translating?.let { "Translating to $it…" } ?: "Hindi, Urdu, Chinese, French and more", false) { onOpen(Sheet.TRANSLATE) })
            }
            Sheet.ONLINE -> online.orEmpty().map { r -> Option(r.languageName, r.id, false) { c.addOnlineSubtitle(r); onClose() } }
            Sheet.TRANSLATE -> com.goat.home.cs.SubtitleTranslator.languages.map { (code, name) ->
                Option(name, if (code == com.goat.home.cs.SubtitleTranslator.languages.first().first) "From: ${c.translateSourceName()}" else null, false) {
                    c.translateSubtitles(code); onClose()
                }
            }
            Sheet.SUB_STYLE -> if (true) emptyList() else buildList {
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
            Sheet.ENGINE -> listOf(Option("ExoPlayer (playing)", "What the official CloudStream app uses: extensions are made for it", true) { onClose() })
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
        if (options.isEmpty()) Text(when {
            sheet == Sheet.ONLINE && online == null -> "Searching OpenSubtitles…"
            sheet == Sheet.ONLINE -> onlineError ?: "No subtitles found"
            else -> "Nothing to choose here yet"
        }, style = MaterialTheme.typography.bodyMedium,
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

/**
 * Subtitle style, as in Stream Goat: a preview, then size, colour, font, bold, edge, background and height as chips.
 * Changes show on the video at once.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SubtitleStylePanel(c: PlayerController, modifier: Modifier, onStyle: () -> Unit, onClose: () -> Unit) {
    var v by remember { mutableIntStateOf(0) }
    fun change(block: () -> Unit) { block(); v++; onStyle() }
    val s = Settings
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(30); runCatching { first.requestFocus() } }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)).pointerInput(Unit) { detectTapGestures { onClose() } })
    Column(modifier.fillMaxHeight().width(480.dp).background(Palette.surface.copy(alpha = 0.97f), RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp))
        .pointerInput(Unit) { detectTapGestures { } }.padding(horizontal = 22.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Subtitle style", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            PillButton("Done", null, primary = false, compact = true) { onClose() }
        }
        // The preview, drawn with the chosen look.
        key(v) {
            Box(Modifier.padding(vertical = 12.dp).fillMaxWidth().height(110.dp)
                .background(Brush.verticalGradient(listOf(Color(0xFF2B3440), Color(0xFF151A20))), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.BottomCenter) {
                val col = Color(0xFF000000 or SubtitleStyle.rgb(s.subtitleColor).toLong())
                val size = when (s.subtitleSize) { "TINY" -> 12; "SMALL" -> 14; "LARGE" -> 20; "HUGE" -> 24; else -> 17 }
                val family = when (s.subtitleFont) { "SERIF" -> androidx.compose.ui.text.font.FontFamily.Serif; "MONO" -> androidx.compose.ui.text.font.FontFamily.Monospace
                    else -> androidx.compose.ui.text.font.FontFamily.SansSerif }
                val shadow = when (s.subtitleEdge) {
                    "NONE" -> null
                    "SHADOW" -> androidx.compose.ui.graphics.Shadow(Color.Black, androidx.compose.ui.geometry.Offset(3f, 3f), 4f)
                    else -> androidx.compose.ui.graphics.Shadow(Color.Black, androidx.compose.ui.geometry.Offset(0f, 0f), 6f)
                }
                Text("[door creaks]\nIs anyone there? I heard something.", color = col, fontSize = androidx.compose.ui.unit.TextUnit(size.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp),
                    fontFamily = family, fontWeight = if (s.subtitleBold) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    style = androidx.compose.ui.text.TextStyle(shadow = shadow),
                    modifier = Modifier.padding(bottom = (10 + s.subtitleHeight * 14).dp)
                        .then(if (s.subtitleBackground) Modifier.background(Color.Black.copy(alpha = s.subtitleBackgroundOpacity / 100f)) else Modifier)
                        .padding(horizontal = 6.dp, vertical = 2.dp))
            }
        }
        Text("Changes show on the video at once and are kept for every video.", style = MaterialTheme.typography.bodySmall)
        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
            item {
                key(v) {
                    StyleChips("Size", SubtitleStyle.sizes, s.subtitleSize, Modifier.focusRequester(first)) { change { s.subtitleSize = it } }
                    StyleChips("Text colour", SubtitleStyle.colors, s.subtitleColor, dots = true) { change { s.subtitleColor = it } }
                    StyleChips("Font", SubtitleStyle.fonts, s.subtitleFont) { change { s.subtitleFont = it } }
                    SwitchRow("Bold", "Thicker letters", s.subtitleBold) { on -> change { s.subtitleBold = on } }
                    StyleChips("Edge", SubtitleStyle.edges, s.subtitleEdge) { change { s.subtitleEdge = it } }
                    SwitchRow("Background box", "A box behind the text", s.subtitleBackground) { on -> change { s.subtitleBackground = on } }
                    if (s.subtitleBackground) StyleChips("Box darkness", SubtitleStyle.opacities.map { it.first.toString() to it.second },
                        s.subtitleBackgroundOpacity.toString()) { change { s.subtitleBackgroundOpacity = it.toInt() } }
                    StyleChips("Height on screen", SubtitleStyle.heights.map { it.first.toString() to it.second }, s.subtitleHeight.toString()) {
                        change { s.subtitleHeight = it.toInt() }
                    }
                    // Clean-up of subtitle files (the extension's, online and translated ones): the file is shown again.
                    SwitchRow("Italic", "Slanted letters (subtitle files)", s.subtitleItalic) { on -> change { s.subtitleItalic = on }; c.reloadSubtitle() }
                    SwitchRow("All capitals", "SHOUTY BUT EASY TO READ (subtitle files)", s.subtitleUppercase) { on -> change { s.subtitleUppercase = on }; c.reloadSubtitle() }
                    SwitchRow("Remove closed captions", "Hides [door knocks], (laughs), ♪ lyrics and NAME: labels", s.subtitleNoCaptions) { on -> change { s.subtitleNoCaptions = on }; c.reloadSubtitle() }
                    SwitchRow("Remove ads", "Hides \"Subtitles by…\" and website lines", s.subtitleNoAds) { on -> change { s.subtitleNoAds = on }; c.reloadSubtitle() }
                    Row(Modifier.padding(top = 14.dp)) {
                        PillButton("Reset to default", null, primary = false, compact = true) {
                            change {
                                s.subtitleSize = "NORMAL"; s.subtitleColor = "#ffffff"; s.subtitleFont = "DEFAULT"; s.subtitleBold = false
                                s.subtitleEdge = "OUTLINE"; s.subtitleBackground = false; s.subtitleBackgroundOpacity = 60; s.subtitleHeight = 0
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun StyleChips(title: String, options: List<Pair<String, String>>, selected: String, modifier: Modifier = Modifier, dots: Boolean = false, onPick: (String) -> Unit) {
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
    androidx.compose.foundation.layout.FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            Row(Modifier.card(RoundedCornerShape(50)) { onPick(value) }
                .then(if (on) Modifier.border(1.5.dp, Palette.accent, RoundedCornerShape(50)) else Modifier)
                .background(Palette.surfaceHigh, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (dots) Box(Modifier.padding(end = 8.dp).size(14.dp).background(Color(0xFF000000 or SubtitleStyle.rgb(value).toLong()), CircleShape))
                Text(label, style = MaterialTheme.typography.labelLarge)
                if (on) Icon(Icons.Filled.Check, null, tint = Palette.accent, modifier = Modifier.padding(start = 6.dp).size(16.dp))
            }
        }
    }
}

/** In picture in picture: only the video, no controls. */
@Composable
private fun inPip(): Boolean {
    val ctx = LocalContext.current
    androidx.compose.ui.platform.LocalConfiguration.current  // read so this recomposes when the window changes
    return ctx.findActivity()?.isInPictureInPictureMode == true
}

/** Seeking with ← → held down: 10 s steps, then 30 s, then a minute. */
private fun seekStep(repeat: Int): Long = when {
    repeat >= 20 -> 60_000L
    repeat >= 6 -> 30_000L
    else -> 10_000L
}
