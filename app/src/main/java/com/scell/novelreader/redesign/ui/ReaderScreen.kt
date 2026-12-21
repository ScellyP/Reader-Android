package com.scell.novelreader.redesign.ui

import android.text.format.DateFormat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scell.novelreader.redesign.data.ChapterParsing
import com.scell.novelreader.redesign.data.SmartScroll
import com.scell.novelreader.redesign.data.Span
import com.scell.novelreader.redesign.ui.components.Ico
import com.scell.novelreader.redesign.ui.components.Icon
import com.scell.novelreader.redesign.ui.components.Ornament
import com.scell.novelreader.redesign.ui.theme.LocalReaderColors
import com.scell.novelreader.redesign.ui.theme.ReaderFonts
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Date
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt

// Gesture numbers from reader.js (all in dp, which is what a CSS px is on this app's page).
private const val TAP_MAX_MOVE_DP = 24f
private const val SWIPE_MIN_DP = 40f
private const val SWIPE_MIN_EDGE_DP = 30f
private const val SWIPE_MAX_ANGLE = 52.0
private const val SWIPE_MAX_ANGLE_EDGE = 60.0
private const val TOPBAR_SCROLL_DP = 8f

/**
 * Turn this to -1f if the page flip turns the wrong way on a device (the CSS rotateY and Compose's rotationY
 * may disagree about which side is "positive").
 */
private const val FLIP_SIGN = 1f

/**
 * The reading screen: the chapter text, the top bar that hides while you scroll down, the status clock, the
 * side menu, and the same gestures as the page (tap right half to page, swipe left for the next chapter, swipe
 * right from the left half for the menu).
 */
@OptIn(FlowPreview::class, ExperimentalLayoutApi::class)
@Composable
fun ReaderScreen(
    vm: ReaderViewModel,
    appVersion: String,
    onFetch: () -> Unit,
    onDeleteChapters: (Int) -> Unit,
    onUpdateAction: (String) -> Unit,
    onAutoUpdate: (Boolean) -> Unit,
    onCheckUpdate: () -> Unit,
) {
    val c = LocalReaderColors.current
    val a = vm.appearance
    val chapter = vm.chapter
    val density = LocalDensity.current
    val scroll = rememberScrollState()

    val navBottomDp = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val statusTopDp = with(density) { WindowInsets.statusBarsIgnoringVisibility.getTop(this).toDp() }

    var topbarHeightPx by remember { mutableIntStateOf(0) }
    val topbarHeightDp = if (topbarHeightPx > 0) with(density) { topbarHeightPx.toDp() } else 57.dp
    var topbarHidden by remember { mutableStateOf(false) }
    val topbarShift by animateFloatAsState(if (topbarHidden) 1f else 0f, tween(220, easing = CubicBezierEasing(.2f, .7f, .2f, 1f)), label = "topbar")

    // While a slider in the Reading panel is dragged, the bar and clock fade away too (peek mode).
    val peekAlpha by animateFloatAsState(if (vm.peeking) 0f else 1f, tween(200), label = "peek")

    val paragraphs = remember(chapter) { chapter?.let { ChapterParsing.paragraphsOf(it) } ?: emptyList() }

    // ---- paging: the tap zones and the volume keys both scroll "tapScrollLines" lines ----
    val lineHeightPx = with(density) { (a.fontSize * a.lineHeight).toFloat().dp.toPx() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // The gesture handler below is created once, so it reads the current settings through this.
    val pageDistance = rememberUpdatedState(a.tapScrollLines * lineHeightPx)
    // Where the visible text pane and each paragraph are on screen: what smart scroll measures.
    val viewport = remember { ViewportInfo() }
    val paragraphCoords = remember { HashMap<Int, LayoutCoordinates>() }
    val smartOn = rememberUpdatedState(a.smartScroll)
    val topbarPx = rememberUpdatedState(topbarHeightPx)
    val paragraphCount = rememberUpdatedState(paragraphs.size)

    /** Smart scroll: how far to move so the paragraph cut off at the edge is whole. Null = nothing is cut off (use the fixed distance). */
    fun smartDelta(down: Boolean): Float? {
        val spans = (0 until paragraphCount.value).mapNotNull { i ->
            val co = paragraphCoords[i] ?: return@mapNotNull null
            if (!co.isAttached) return@mapNotNull null
            val top = co.positionInRoot().y - viewport.top
            Span(top, top + co.size.height)
        }
        // Scrolling down the top bar hides, scrolling up it comes back over the top of the text.
        val paneTop = if (down) 0f else topbarPx.value.toFloat()
        return SmartScroll.delta(spans, paneTop, viewport.height, down)
    }

    fun pageScroll(down: Boolean) {
        val fixed = pageDistance.value
        val delta = (if (smartOn.value) smartDelta(down) else null) ?: (if (down) fixed else -fixed)
        scope.launch { scroll.animateScrollBy(delta, tween(320, easing = FastOutSlowInEasing)) }
    }

    LaunchedEffect(Unit) { vm.scrollRequests.collect { down -> if (!vm.menuOpen && !vm.libraryOpen) pageScroll(down) } }

    // ---- new chapter: back to where you stopped (or the top), top bar visible ----
    LaunchedEffect(chapter?.filename) {
        val ch = chapter ?: return@LaunchedEffect
        topbarHidden = false
        scroll.scrollTo(0)
        val fraction = vm.progressOf(ch)
        // Opening a paragraph bookmark: the effect below scrolls there instead.
        if (fraction > 0f && vm.scrollToParagraph == null) {
            // Let the new text be laid out before reading how far there is to scroll.
            androidx.compose.runtime.withFrameNanos { }
            androidx.compose.runtime.withFrameNanos { }
            val max = withTimeoutOrNull(1500) { snapshotFlow { scroll.maxValue }.first { it > 0 } }
            if (max != null) scroll.scrollTo((fraction * max).roundToInt())
        }
    }

    // Opening a bookmark on a paragraph: scroll it to the middle of the screen once its chapter is laid out.
    LaunchedEffect(vm.scrollToParagraph, chapter?.filename) {
        val target = vm.scrollToParagraph ?: return@LaunchedEffect
        var tries = 0
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        while (tries < 30 && !(paragraphCoords[target]?.isAttached == true && scroll.maxValue > 0)) {
            androidx.compose.runtime.withFrameNanos { }
            tries++
        }
        val co = paragraphCoords[target]
        if (co != null && co.isAttached) {
            val top = co.positionInRoot().y - viewport.top
            val centred = viewport.height / 2f - co.size.height / 2f
            scroll.animateScrollTo((scroll.value + top - centred).roundToInt().coerceIn(0, scroll.maxValue))
        }
        vm.scrollToParagraph = null
    }

    // Remember how far you got, a moment after the scrolling stops.
    LaunchedEffect(chapter?.filename) {
        val ch = chapter ?: return@LaunchedEffect
        snapshotFlow { scroll.value }.debounce(400).collect { v ->
            val max = scroll.maxValue
            vm.saveProgress(ch, if (max > 0) v.toFloat() / max else 0f)
        }
    }

    // The top bar slides away when you scroll down and comes back when you scroll up or reach the top.
    LaunchedEffect(Unit) {
        val threshold = with(density) { TOPBAR_SCROLL_DP.dp.toPx() }
        var last = scroll.value
        snapshotFlow { scroll.value }.collect { v ->
            val delta = v - last
            when {
                v <= threshold -> { topbarHidden = false; last = v }
                delta > threshold -> { topbarHidden = true; last = v }
                delta < -threshold -> { topbarHidden = false; last = v }
            }
        }
    }

    // ---- page flip ----
    val rotation = remember { Animatable(0f) }
    val flipScale = remember { Animatable(1f) }
    val flipAlpha = remember { Animatable(1f) }
    val flipNext = vm.flip?.direction != FlipDirection.Prev
    LaunchedEffect(vm.flip?.serial) {
        val f = vm.flip ?: return@LaunchedEffect
        val d = a.flipDuration
        val e = CubicBezierEasing(.4f, 0f, .2f, 1f)
        val sign = FLIP_SIGN * if (f.direction == FlipDirection.Next) 1f else -1f
        val mid = (d * 0.55f).toInt()
        val late = (d * 0.8f).toInt()
        rotation.snapTo(-72f * sign); flipScale.snapTo(0.95f); flipAlpha.snapTo(0.45f)
        coroutineScope {
            launch { rotation.animateTo(0f, keyframes { durationMillis = d; -72f * sign at 0 using e; 12f * sign at mid using e; -3f * sign at late using e }) }
            launch { flipScale.animateTo(1f, keyframes { durationMillis = d; 0.95f at 0 using e; 1f at mid }) }
            launch { flipAlpha.animateTo(1f, keyframes { durationMillis = d; 0.45f at 0 using e; 1f at mid }) }
        }
    }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize()) {
            StatusClock(statusTopDp, Modifier.graphicsLayer { alpha = peekAlpha })
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val phone = maxWidth <= 720.dp
                val sideDp = if (phone) 20.dp else 28.dp
                val topPadDp = topbarHeightDp + if (phone) 30.dp else 56.dp
                val bottomPadDp = navBottomDp + if (phone) 120.dp else 110.dp

                Box(
                    Modifier
                        .fillMaxSize()
                        .readerGestures(
                            onOpenMenu = { vm.menuOpen = true },
                            onNext = { if (vm.hasNext) vm.nextChapter() },
                            onTap = { pos, size -> if (pos.x >= size.width * 0.5f) pageScroll(pos.y >= size.height * 0.5f) },
                        )
                        .graphicsLayer {
                            rotationY = rotation.value
                            scaleX = flipScale.value
                            scaleY = flipScale.value
                            alpha = flipAlpha.value
                            cameraDistance = 12f * this.density // this.density: the layer's screen density (a Float), not the Density object declared above
                            transformOrigin = TransformOrigin(if (flipNext) 0f else 1f, 0.5f)
                        },
                ) {
                    Column(
                        Modifier.fillMaxSize()
                            .onGloballyPositioned { viewport.top = it.positionInRoot().y; viewport.height = it.size.height.toFloat() }
                            .verticalScroll(scroll),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (chapter == null) {
                            EmptyState(vm, Modifier.padding(top = topPadDp, start = sideDp, end = sideDp))
                        } else {
                            ChapterBody(
                                vm = vm, title = chapter.title, paragraphs = paragraphs, coords = paragraphCoords,
                                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
                                    .padding(start = sideDp, end = sideDp, top = topPadDp, bottom = bottomPadDp),
                            )
                        }
                    }
                }

                TopBar(
                    vm = vm,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .onSizeChanged { topbarHeightPx = it.height }
                        .graphicsLayer { translationY = -(size.height + 1f) * topbarShift; alpha = peekAlpha },
                    onMenu = { vm.menuOpen = !vm.menuOpen },
                )
            }
        }

        ChapterDrawer(
            open = vm.menuOpen, vm = vm, appVersion = appVersion,
            onClose = { vm.menuOpen = false }, onFetch = onFetch, onDeleteChapters = onDeleteChapters,
            onUpdateAction = onUpdateAction, onAutoUpdate = onAutoUpdate, onCheckUpdate = onCheckUpdate,
        )
        PanelLayer(vm)
    }
}

/** Where the text pane is on screen (set by onGloballyPositioned, read when a tap needs to measure). */
private class ViewportInfo { var top = 0f; var height = 0f }

/** The small clock in the status-bar row (the system bar itself is hidden), like #status-clock. */
@Composable
private fun StatusClock(height: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val c = LocalReaderColors.current
    val context = LocalContext.current
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (isActive) { now = Date(); delay(15_000) } }
    val text = DateFormat.getTimeFormat(context).format(now)
    Box(modifier.fillMaxWidth().height(height).padding(start = 14.dp), contentAlignment = Alignment.CenterStart) {
        Text(text, color = c.muted, fontFamily = ReaderFonts.ui, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp)
    }
}

@Composable
private fun ChapterBody(vm: ReaderViewModel, title: String, paragraphs: List<String>, coords: HashMap<Int, LayoutCoordinates>, modifier: Modifier) {
    val c = LocalReaderColors.current
    val a = vm.appearance
    val density = LocalDensity.current
    // CSS px are dp here (the page ignores the system font scale), so sizes go dp -> sp without the scale.
    fun px(v: Float) = with(density) { v.dp.toSp() }
    val font = ReaderFonts.forCss(a.fontFamily)
    Column(modifier) {
        Text(
            title, color = c.text, fontFamily = ReaderFonts.newsreader, fontWeight = FontWeight.Medium,
            fontSize = px(34f), lineHeight = px(34f * 1.18f), letterSpacing = px(-0.2f),
        )
        Spacer(Modifier.height(16.dp))
        Ornament(c.muted)
        Spacer(Modifier.height(26.dp))
        val readText = androidx.compose.ui.graphics.Color(com.scell.novelreader.redesign.ui.theme.PaletteMath.parseHex(a.readText))
        val haptic = LocalHapticFeedback.current
        paragraphs.forEachIndexed { i, p ->
            val marked = vm.isParagraphBookmarked(i)
            Box(
                Modifier.fillMaxWidth()
                    .onGloballyPositioned { coords[i] = it }
                    // A bookmarked paragraph: a soft band and a 3dp bar reaching 13dp out to the left, the text itself stays put.
                    .drawBehind {
                        if (marked) {
                            val out = 13.dp.toPx()
                            drawRect(c.accentSoft, topLeft = Offset(-out, 0f), size = Size(size.width + out, size.height))
                            drawRect(c.accent, topLeft = Offset(-out, 0f), size = Size(3.dp.toPx(), size.height))
                        }
                    }
                    // Press and hold (about half a second) to bookmark this paragraph.
                    .pointerInput(i, p) {
                        detectTapGestures(onLongPress = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            vm.toggleParagraphBookmark(i, p)
                        })
                    },
            ) {
                Text(
                    p, color = readText, fontFamily = font,
                    fontSize = px(a.fontSize.toFloat()), lineHeight = px((a.fontSize * a.lineHeight).toFloat()),
                    letterSpacing = px(a.letterSpacing.toFloat()),
                )
            }
            Spacer(Modifier.height(22.dp))
        }
        Spacer(Modifier.height(34.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Ornament(c.muted) }
        Spacer(Modifier.height(22.dp))
        BottomNav(vm)
    }
}

@Composable
private fun BottomNav(vm: ReaderViewModel) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        NavButton("Previous", leading = Icon.ChevronLeft, enabled = vm.hasPrevious, primary = false, modifier = Modifier.weight(1f)) { vm.previousChapter() }
        NavButton("Next", trailing = Icon.ChevronRight, enabled = vm.hasNext, primary = true, modifier = Modifier.weight(1f)) { vm.nextChapter() }
    }
}

@Composable
private fun NavButton(
    label: String, enabled: Boolean, primary: Boolean, modifier: Modifier,
    leading: Icon? = null, trailing: Icon? = null, onClick: () -> Unit,
) {
    val c = LocalReaderColors.current
    val shape = RoundedCornerShape(12.dp)
    val fg = if (primary && enabled) c.accentStrong else c.text
    Row(
        modifier
            .height(52.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.3f }
            .clip(shape)
            .background(if (primary && enabled) c.accentSoft else Color.Transparent)
            .border(BorderStroke(1.dp, if (primary && enabled) c.accentLine else c.border), shape)
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) { Ico(leading, fg, 18.dp); Spacer(Modifier.width(6.dp)) }
        Text(label, color = fg, fontFamily = ReaderFonts.ui, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        if (trailing != null) { Spacer(Modifier.width(6.dp)); Ico(trailing, fg, 18.dp) }
    }
}

@Composable
private fun EmptyState(vm: ReaderViewModel, modifier: Modifier) {
    val c = LocalReaderColors.current
    val text = when {
        vm.loading -> "Loading\u2026"
        vm.novel == null -> "Choose a novel from the library."
        else -> "No chapters found in this novel yet. Put .txt chapter files in its folder, or use \u201CFetch new chapters\u201D in the menu."
    }
    Text(text, color = c.muted, fontFamily = ReaderFonts.ui, fontSize = 15.sp, modifier = modifier)
}

/** Menu, previous / next chapter, font, text size. (Bookmarks, theme and the player buttons come in later stages.) */
@Composable
private fun TopBar(vm: ReaderViewModel, modifier: Modifier, onMenu: () -> Unit) {
    val c = LocalReaderColors.current
    val a = vm.appearance
    Column(modifier.fillMaxWidth().background(c.panel)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            SquareButton(Icon.Menu, badge = vm.updateDot, onClick = onMenu)
            SquareButton(Icon.ChevronLeft, enabled = vm.hasPrevious) { vm.previousChapter() }
            SquareButton(Icon.ChevronRight, enabled = vm.hasNext) { vm.nextChapter() }
            Spacer(Modifier.weight(1f))
            FontPicker(current = a.fontFamily) { css -> vm.updateAppearance { it.copy(fontFamily = css) } }
            SquareButton(Icon.Minus, enabled = a.fontSize > 13) { vm.updateAppearance { it.copy(fontSize = (it.fontSize - 1).coerceAtLeast(13)) } }
            SquareButton(Icon.Plus, enabled = a.fontSize < 32) { vm.updateAppearance { it.copy(fontSize = (it.fontSize + 1).coerceAtMost(32)) } }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))
    }
}

@Composable
private fun FontPicker(current: String, onPick: (String) -> Unit) {
    val c = LocalReaderColors.current
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Box {
        Row(
            Modifier.height(40.dp).clip(shape).border(BorderStroke(1.dp, c.border), shape).clickable { open = true }.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(ReaderFonts.labelFor(current), color = c.text, fontFamily = ReaderFonts.ui, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Ico(Icon.ChevronDown, c.muted, 14.dp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, modifier = Modifier.background(c.panel2)) {
            ReaderFonts.choices.forEach { (label, css) ->
                DropdownMenuItem(
                    text = { Text(label, color = if (css == current) c.accentStrong else c.text, fontFamily = ReaderFonts.forCss(css), fontSize = 15.sp) },
                    onClick = { open = false; onPick(css) },
                )
            }
        }
    }
}

/**
 * Watches every touch on the page without taking it from the text scroller, and decides at the end what it
 * was, with the page's numbers: a swipe left = next chapter, a swipe right that starts in the left half =
 * open the menu, a small movement = a tap. A long press is neither (bookmarks use it in a later stage).
 */
private fun Modifier.readerGestures(
    onOpenMenu: () -> Unit,
    onNext: () -> Unit,
    onTap: (Offset, IntSize) -> Unit,
): Modifier = pointerInput(Unit) {
    val tapMax = TAP_MAX_MOVE_DP.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val start = down.position
        var last = start
        var peakDx = 0f
        var peakDy = 0f
        var multiTouch = false
        var endTime = down.uptimeMillis
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.size > 1) multiTouch = true
            val ch = event.changes.firstOrNull { it.id == down.id } ?: break
            last = ch.position
            endTime = ch.uptimeMillis
            val dx = last.x - start.x
            if (abs(dx) > abs(peakDx)) { peakDx = dx; peakDy = last.y - start.y }
            if (!ch.pressed) break
        }
        if (multiTouch) return@awaitEachGesture

        val dxEnd = last.x - start.x
        val dyEnd = last.y - start.y
        val usePeak = abs(peakDx) > abs(dxEnd) // a swipe that drifted back still counts as the swipe
        val swipeDx = if (usePeak) peakDx else dxEnd
        val swipeDy = if (usePeak) peakDy else dyEnd
        val rightward = swipeDx > 0f
        val fromLeftHalf = rightward && start.x <= size.width * 0.5f
        val minDist = (if (fromLeftHalf) SWIPE_MIN_EDGE_DP else SWIPE_MIN_DP).dp.toPx()
        val maxAngle = if (fromLeftHalf) SWIPE_MAX_ANGLE_EDGE else SWIPE_MAX_ANGLE
        val angle = Math.toDegrees(atan2(abs(swipeDy).toDouble(), abs(swipeDx).toDouble()))
        if (abs(swipeDx) >= minDist && angle <= maxAngle) {
            if (rightward) { if (fromLeftHalf) onOpenMenu() } else onNext()
            return@awaitEachGesture
        }
        if (abs(dxEnd) > tapMax || abs(dyEnd) > tapMax) return@awaitEachGesture
        if (endTime - down.uptimeMillis > 500) return@awaitEachGesture // a long press, not a tap
        onTap(last, size)
    }
}
