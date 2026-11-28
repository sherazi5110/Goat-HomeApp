package com.goat.home.cs.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import com.lagradost.cloudstream3.SearchResponse

/** Goat Home's colours (the launcher's dark glass look, with its warm accent). */
object Palette {
    var background = Color(0xFF0B0B10)
    var surface = Color(0xFF15151C)
    var surfaceHigh = Color(0xFF22222C)
    var card = Color(0xFF17171F)
    var outline = Color(0xFF34343C)
    var accent = Color(0xFFFFB36B)
    private var themeBg: Color? = null
    private var themeAccent: Color? = null

    /** Takes the launcher's theme (Settings → Theme): its background for the surfaces, its accent. Returns whether it changed. */
    fun load(c: android.content.Context): Boolean {
        val bg = Color(com.goat.home.ThemeColors.background(c))
        val acc = Color(com.goat.home.ThemeColors.accent(c))
        // Compare with the theme's own colours: [background] is a darker shade of it, so comparing with that
        // never matched and the screens restarted every time they came to the front.
        if (bg == themeBg && acc == themeAccent) return false
        themeBg = bg; themeAccent = acc
        fun lift(f: Float) = androidx.compose.ui.graphics.lerp(bg, Color.White, f)
        background = androidx.compose.ui.graphics.lerp(bg, Color.Black, 0.25f)
        surface = lift(0.06f); surfaceHigh = lift(0.12f); card = lift(0.08f); outline = lift(0.2f)
        accent = acc
        return true
    }
    val text = Color.White
    val muted = Color(0xFFA1A1AA)
    val tmdb = Color(0xFF01B4E4)
    val imdb = Color(0xFFF5C518)
    val watched = Color(0xFF4ADE80)
    val live = Color(0xFFE11D48)
}

private val base = TextStyle(color = Palette.text)
private val typography = Typography(
    displayLarge = base.copy(fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1).sp, lineHeight = 48.sp),
    displayMedium = base.copy(fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 38.sp),
    headlineSmall = base.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
    titleLarge = base.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold),
    titleMedium = base.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = base.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = base.copy(fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = base.copy(fontSize = 13.sp, lineHeight = 18.sp, color = Palette.muted),
    bodySmall = base.copy(fontSize = 12.sp, lineHeight = 16.sp, color = Palette.muted),
    labelLarge = base.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = base.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = base.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
)

@Composable
fun GoatTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(primary = Palette.accent, background = Palette.background, surface = Palette.surface,
            onSurface = Color.White, onBackground = Color.White, surfaceContainer = Palette.surface),
        typography = typography, content = content,
    )
}

/** Goat Home runs on a remote. */
val isTv: Boolean get() = true
val isWide: Boolean get() = true

/**
 * Click, long-press and remote focus in one (Stream Goat's card): the focused item gets a white ring
 * and grows a little.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.card(
    shape: Shape = RoundedCornerShape(10.dp),
    focusScale: Float = 1.06f,
    onFocus: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") selectFirst: Boolean = false,
    onClick: () -> Unit,
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) focusScale else 1f, label = "focus")
    this
        // Grows when selected only in how it's drawn: its size for scrolling stays the same, so the page doesn't move.
        .drawWithContent {
            if (scale == 1f) drawContent()
            else withTransform({ scale(scale, scale, center) }) { this@drawWithContent.drawContent() }
        }
        .onFocusChanged {
            focused = it.isFocused
            if (it.isFocused) onFocus?.invoke()
        }
        .then(if (focused) Modifier.border(3.dp, Color.White, shape) else Modifier)
        .clip(shape)
        .mouseClicks(onClick, onLongClick)
        .combinedClickable(onLongClick = onLongClick, onClick = onClick)
}

/** A row whose → at the last item stays put. */
fun Modifier.stopAtRowEnd(): Modifier = this.focusProperties {
    onExit = { if (requestedFocusDirection == FocusDirection.Right) cancelFocusChange() }
}.focusGroup()

/** A network image with the extension's headers (some sites refuse posters without a Referer). */
@Composable
fun NetImage(
    url: String?,
    modifier: Modifier = Modifier,
    headers: Map<String, String>? = null,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    placeholder: Boolean = true,
) {
    val context = LocalContext.current
    if (url.isNullOrBlank()) {
        if (placeholder) Box(modifier.background(Palette.surfaceHigh))
        return
    }
    val request = remember(url, headers) {
        ImageRequest.Builder(context).data(url).apply {
            if (!headers.isNullOrEmpty()) httpHeaders(NetworkHeaders.Builder().apply { headers.forEach { (k, v) -> set(k, v) } }.build())
        }.build()
    }
    AsyncImage(model = request, contentDescription = null, contentScale = contentScale, alignment = alignment,
        modifier = if (placeholder) modifier.background(Palette.surfaceHigh) else modifier)
}

@Composable
fun ScoreBadge(text: String, modifier: Modifier = Modifier) {
    Row(modifier.background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Star, null, tint = Color.White, modifier = Modifier.size(10.dp))
        Spacer(Modifier.width(3.dp))
        Text(text, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

fun SearchResponse.scoreText(): String? = score?.toString(10)?.takeIf { it != "0" && it != "0.0" }

/** Bumped when the library changes (My list, hidden titles, history), so posters and cards redraw. */
object LibraryVersion {
    var value by mutableIntStateOf(0)
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    init { com.goat.home.cs.Library.onChange { main.post { value++ } } }
}

/**
 * A poster in a catalogue row or a grid: image with its score, the title under it. Hold OK (or long-press) for
 * Hide this title, My list and More info. Hidden titles don't show.
 */
@Composable
fun PosterCard(item: SearchResponse, width: Dp, modifier: Modifier = Modifier, landscape: Boolean = false,
               onFocus: (() -> Unit)? = null, onClick: () -> Unit) {
    val lib = LibraryVersion.value
    val hidden = remember(lib, item.url) { com.goat.home.cs.Library.isHidden(item.apiName, item.url) }
    if (hidden) return
    var menu by remember { mutableStateOf(false) }
    Column(modifier.width(width)) {
        Box(Modifier.fillMaxWidth().aspectRatio(if (landscape) 16f / 9f else 2f / 3f).card(onFocus = onFocus, onLongClick = { menu = true }, onClick = onClick)) {
            androidx.compose.material3.DropdownMenu(menu, { menu = false }, Modifier.freshOkOnly()) {
                val inList = remember(lib, item.url) { com.goat.home.cs.Library.isBookmarked(item.apiName, item.url) }
                androidx.compose.material3.DropdownMenuItem(text = { Text("More info") }, onClick = { menu = false; openTitle(item) })
                androidx.compose.material3.DropdownMenuItem(text = { Text(if (inList) "Remove from My list" else "Add to My list") }, onClick = {
                    menu = false
                    com.goat.home.cs.Library.toggleBookmark(com.goat.home.cs.Bookmark(item.apiName, item.url, item.name, item.posterUrl, item.type?.name, System.currentTimeMillis()))
                })
                androidx.compose.material3.DropdownMenuItem(text = { Text("Hide this title") }, onClick = {
                    menu = false
                    com.goat.home.cs.Library.hide(com.goat.home.cs.Bookmark(item.apiName, item.url, item.name, item.posterUrl, item.type?.name, System.currentTimeMillis()))
                    com.goat.home.cs.App.toast("Hidden. Bring it back in Settings → Hidden titles")
                })
            }
            NetImage(item.posterUrl, Modifier.fillMaxSize(), item.posterHeaders)
            item.scoreText()?.let { ScoreBadge(it, Modifier.align(Alignment.TopStart).padding(6.dp)) }
        }
        Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp))
    }
}

@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.25f))) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(3.dp).background(Palette.accent))
    }
}

/** A rounded chip: "PG-13", "TMDB 8.2"… */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, label: String? = null, labelColor: Color = Palette.muted) {
    Row(modifier.background(Palette.surfaceHigh, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        label?.let { Text(it, color = labelColor, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
        Text(text, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
    }
}

/** The big rounded buttons ("Play", "Watch live"…). */
@Composable
fun PillButton(text: String, icon: ImageVector?, modifier: Modifier = Modifier, primary: Boolean = true, compact: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier.card(shape = shape, focusScale = 1.04f, onClick = onClick)
            .background(if (primary) Palette.accent else Color.White.copy(alpha = 0.16f), shape)
            .padding(horizontal = if (compact) 18.dp else 22.dp, vertical = if (compact) 9.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
    ) {
        val fg = if (primary) Color.Black else Color.White
        icon?.let { Icon(it, null, tint = fg, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(text, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun IconAction(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) {
    Icon(icon, label, tint = tint, modifier = Modifier.size(42.dp).card(RoundedCornerShape(50), onClick = onClick)
        .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(50)).padding(10.dp))
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (action != null && onAction != null) {
            Text(action, style = MaterialTheme.typography.labelMedium, color = Palette.muted,
                modifier = Modifier.padding(start = 12.dp).card(RoundedCornerShape(6.dp), onClick = onAction).padding(horizontal = 8.dp, vertical = 4.dp))
        }
    }
}

@Composable
fun Spinner(modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Palette.accent, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
    }
}

@Composable
fun EmptyState(title: String, text: String, modifier: Modifier = Modifier, button: String? = null, onButton: (() -> Unit)? = null) {
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 560.dp))
        if (button != null && onButton != null) PillButton(button, null, Modifier.padding(top = 8.dp), onClick = onButton)
    }
}

/** A dialog with a title, content and Cancel / confirm buttons (works with a remote). */
@Composable
fun SimpleDialog(title: String, onClose: () -> Unit, confirm: String? = null, onConfirm: () -> Unit = {}, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.padding(24.dp).widthIn(max = 600.dp).fillMaxWidth()
            .background(Palette.surface, RoundedCornerShape(22.dp)).border(1.dp, Palette.outline, RoundedCornerShape(22.dp)).padding(20.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 10.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { content() }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                PillButton(if (confirm == null) "Close" else "Cancel", null, primary = false, compact = true) { onClose() }
                if (confirm != null) PillButton(confirm, Icons.Filled.Check, compact = true) { onConfirm() }
            }
        }
    }
}

@Composable
fun SwitchRow(title: String, text: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().card(RoundedCornerShape(10.dp), focusScale = 1.02f) { onChange(!checked) }.padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            text?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
        Switch(checked, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = Palette.accent))
    }
}

/** Minutes as "2h 4m". */
fun formatMinutes(minutes: Int): String = if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"

/** Seconds as "1:02:03" or "11:08". */
fun clock(seconds: Double): String {
    val s = seconds.toLong().coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/** Keys that stay unique even when an extension returns the same item twice (Compose closes on a repeated key). */
fun <T> uniqueKeys(items: List<T>, key: (T) -> Any): List<String> {
    val used = HashSet<String>(items.size * 2)
    return items.map { item ->
        val b = key(item).toString()
        var k = b
        var n = 1
        while (!used.add(k)) k = "$b#${++n}"
        k
    }
}

inline fun <T> androidx.compose.foundation.lazy.LazyListScope.uniqueItems(
    items: List<T>, noinline key: (T) -> Any,
    crossinline content: @Composable androidx.compose.foundation.lazy.LazyItemScope.(T) -> Unit,
) {
    val keys = uniqueKeys(items, key)
    items(items.size, key = { keys[it] }) { content(items[it]) }
}

inline fun <T> androidx.compose.foundation.lazy.grid.LazyGridScope.uniqueItems(
    items: List<T>, noinline key: (T) -> Any,
    crossinline content: @Composable androidx.compose.foundation.lazy.grid.LazyGridItemScope.(T) -> Unit,
) {
    val keys = uniqueKeys(items, key)
    items(items.size, key = { keys[it] }) { content(items[it]) }
}

/**
 * For a menu opened by holding OK (Stream Goat's fix): the remote keeps sending OK while it's held, and the menu
 * received those and the release, so letting go picked its first entry ("Mark as watched"). Until a new OK press,
 * OK is ignored here: the menu waits for you to move to an entry and press OK.
 */
fun Modifier.freshOkOnly(): Modifier = composed {
    var armed by remember { mutableStateOf(false) }
    this.onPreviewKeyEvent { e ->
        val k = e.nativeKeyEvent
        val ok = k.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER || k.keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
            k.keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER || k.keyCode == android.view.KeyEvent.KEYCODE_BUTTON_A
        when {
            !ok -> false
            k.action == android.view.KeyEvent.ACTION_DOWN && k.repeatCount == 0 -> { armed = true; false }
            k.action == android.view.KeyEvent.ACTION_DOWN -> !armed
            else -> !armed
        }
    }
}
