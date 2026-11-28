package com.goat.home.cs.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs

/*
 * Lists on a TV, with a remote and with a mouse.
 *
 * Android TV's own scrolling puts every newly selected item at a fixed spot (30% in). A row then slides each time you
 * go back and forth, and because a selected poster grows a little, the page moved by a few pixels on every press:
 * the "shaking". Here a row only scrolls when the selected poster would be cut off, and a page only scrolls when the
 * selected row leaves the calm middle of the screen; then the row goes to a fixed height. Sideways moves never move
 * the page.
 */

/** Rows: scroll only as far as needed to show the selected item fully (plus a small margin). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberRowScrolling(margin: Dp = 32.dp): BringIntoViewSpec {
    val px = with(LocalDensity.current) { margin.toPx() }
    return remember(px) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val end = offset + size
                return when {
                    offset >= 0f && end <= containerSize -> 0f
                    size >= containerSize - 2 * px -> offset - px
                    offset < 0f -> offset - px
                    else -> end - containerSize + px
                }
            }
        }
    }
}

/**
 * A page of rows: nothing moves while the selected item is fully between [topInset] and the bottom margin; otherwise
 * it goes to [pivot] of the screen height (but never under the top bar).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberPageScrolling(topInset: Dp = 88.dp, bottomMargin: Dp = 24.dp, pivot: Float = 0.3f): BringIntoViewSpec {
    val density = LocalDensity.current
    val top = with(density) { topInset.toPx() }
    val bottom = with(density) { bottomMargin.toPx() }
    return remember(top, bottom, pivot) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                if (offset >= top && offset + size <= containerSize - bottom) return 0f
                return offset - maxOf(top, containerSize * pivot)
            }
        }
    }
}

/**
 * A horizontal row that works with a remote, touch and a mouse: with a mouse over it, ‹ › appear at its ends (they
 * can't be selected with the remote, so they never get in its way), and a sideways wheel or touchpad moves it too.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvRow(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    verticalAlignment: Alignment.Vertical = Alignment.Top,
    content: LazyListScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    var hover by remember { mutableStateOf(false) }
    var width by remember { mutableIntStateOf(0) }
    Box(Modifier.onSizeChanged { width = it.width }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                val mouse = e.changes.any { it.type == PointerType.Mouse }
                when (e.type) {
                    PointerEventType.Enter, PointerEventType.Move -> if (mouse) hover = true
                    PointerEventType.Exit -> hover = false
                    PointerEventType.Scroll -> {
                        val d = e.changes.first().scrollDelta
                        // Only a sideways wheel or touchpad: the normal wheel keeps moving the page up and down.
                        if (abs(d.x) > abs(d.y) && d.x != 0f) {
                            e.changes.forEach { it.consume() }
                            scope.launch { state.scrollBy(d.x * 80f) }
                        }
                    }
                    else -> {}
                }
            }
        }
    }) {
        CompositionLocalProvider(LocalBringIntoViewSpec provides rememberRowScrolling()) {
            LazyRow(modifier, state, contentPadding, horizontalArrangement = horizontalArrangement,
                verticalAlignment = verticalAlignment, content = content)
        }
        if (hover && state.canScrollBackward) RowArrow(false, Modifier.align(Alignment.CenterStart)) {
            scope.launch { state.animateScrollBy(-width * 0.8f) }
        }
        if (hover && state.canScrollForward) RowArrow(true, Modifier.align(Alignment.CenterEnd)) {
            scope.launch { state.animateScrollBy(width * 0.8f) }
        }
    }
}

@Composable
private fun RowArrow(next: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val fade = if (next) Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)))
    else Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent))
    Box(modifier.width(56.dp).fillMaxHeight().background(fade).focusProperties { canFocus = false }.clickable(onClick = onClick),
        contentAlignment = Alignment.Center) {
        Icon(if (next) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            if (next) "Scroll right" else "Scroll left", tint = Color.White)
    }
}

/**
 * Mouse clicks for [card]: a click is a click, however slowly the button is pressed (air mice are slow), so menus
 * don't open by accident. The menu opens with the right button or by holding the left one for over a second.
 * Touch and the remote are left to the normal handling (tap, long-press, hold OK).
 */
fun Modifier.mouseClicks(onClick: () -> Unit, onLongClick: (() -> Unit)?): Modifier = composed {
    val click by rememberUpdatedState(onClick)
    val longClick by rememberUpdatedState(onLongClick)
    pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val down = awaitPointerEvent(PointerEventPass.Initial)
                if (down.type != PointerEventType.Press) continue
                val first = down.changes.firstOrNull() ?: continue
                if (first.type != PointerType.Mouse) continue
                val secondary = down.buttons.isSecondaryPressed
                val start = first.uptimeMillis
                down.changes.forEach { it.consume() }
                var up: PointerEvent
                do {
                    up = awaitPointerEvent(PointerEventPass.Initial)
                    up.changes.forEach { it.consume() }
                } while (up.changes.any { it.pressed })
                val last = up.changes.first()
                val inside = last.position.x in 0f..size.width.toFloat() && last.position.y in 0f..size.height.toFloat()
                if (!inside) continue
                val held = last.uptimeMillis - start >= 1000
                val menu = longClick
                if (menu != null && (secondary || held)) menu() else click()
            }
        }
    }
}
