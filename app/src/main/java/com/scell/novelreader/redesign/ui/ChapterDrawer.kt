package com.scell.novelreader.redesign.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import kotlinx.coroutines.delay
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.scell.novelreader.redesign.ui.components.CrescentMark
import com.scell.novelreader.redesign.ui.components.Ico
import com.scell.novelreader.redesign.ui.components.Icon
import com.scell.novelreader.redesign.ui.theme.LocalReaderColors
import com.scell.novelreader.redesign.ui.theme.ReaderFonts

private val DrawerEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * The side menu: novel name, search, the chapter list, "Fetch new chapters", the update bar and the version.
 * A phone-style drawer (88% of the width, at most 350dp) that slides in over a dimmed page and closes on a
 * swipe to the left.
 */
@Composable
fun ChapterDrawer(
    open: Boolean,
    vm: ReaderViewModel,
    appVersion: String,
    onClose: () -> Unit,
    onFetch: () -> Unit,
    onDeleteChapters: (upTo: Int) -> Unit,
    onUpdateAction: (String) -> Unit,
    onAutoUpdate: (Boolean) -> Unit,
    onCheckUpdate: () -> Unit,
) {
    val c = LocalReaderColors.current
    val progress by animateFloatAsState(if (open) 1f else 0f, tween(340, easing = DrawerEase), label = "drawer")
    BackHandler(enabled = open, onBack = onClose)
    if (progress <= 0f && !open) return

    var showDelete by remember { mutableStateOf(false) }
    val density = LocalDensity.current

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val panelWidth: Dp = min(maxWidth * 0.88f, 350.dp)
        val closeOnSwipeLeft = Modifier.pointerInput(Unit) {
            var total = 0f
            detectHorizontalDragGestures(
                onDragStart = { total = 0f },
                onDragEnd = { total = 0f },
                onDragCancel = { total = 0f },
            ) { change, dx ->
                total += dx
                if (total < -with(density) { 40.dp.toPx() }) { change.consume(); total = 0f; onClose() }
            }
        }

        // Dimmed page behind the drawer; a tap on it closes the menu.
        Box(
            Modifier
                .fillMaxSize()
                .alpha(progress)
                .background(Color(0x9E040508)) // rgba(4,5,8,.62)
                .then(closeOnSwipeLeft)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        )

        Column(
            Modifier
                .fillMaxHeight()
                .width(panelWidth)
                .graphicsLayer { translationX = -(1f - progress) * size.width }
                .shadow(16.dp, clip = false)
                .background(c.panel)
                .drawBehind { drawLine(c.border, androidx.compose.ui.geometry.Offset(size.width, 0f), androidx.compose.ui.geometry.Offset(size.width, size.height), 1.dp.toPx()) }
                .then(closeOnSwipeLeft)
                // The panel's own background runs under the navigation bar; its content stays above it.
                .navigationBarsPadding(),
        ) {
            DrawerHeader(
                vm, onClose = onClose,
                onDelete = {
                    if (vm.job?.running == true) vm.notice = "Another chapter job is still running. Try again when it has finished."
                    else showDelete = true
                },
                onSwitchNovel = { vm.libraryOpen = true; onClose() },
            )
            ChapterList(
                vm, open, onPick = { vm.openChapter(it); onClose() },
                onFetch = { if (vm.job?.running == true) vm.jobWindowOpen = true else onFetch() },
                modifier = Modifier.weight(1f),
            )
            vm.updateBar?.let { bar -> UpdateBarView(bar, vm.autoUpdate, onUpdateAction, onAutoUpdate, onHide = { vm.hideUpdateBar() }) }
            Row(
                Modifier.fillMaxWidth().drawBehind { drawLine(c.border, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(size.width, 0f), 1.dp.toPx()) }
                    .clickable(onClick = onCheckUpdate).padding(vertical = 12.dp), // tapping the version checks for an update
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                CrescentMark(c.faint)
                Spacer(Modifier.width(8.dp))
                Text(appVersion, color = c.faint, fontFamily = ReaderFonts.ui, fontSize = 12.sp, letterSpacing = 0.4.sp)
            }
        }
    }

    if (showDelete) DeleteChaptersDialog(
        novel = vm.novel ?: "",
        chapterTitles = vm.chapters.map { it.title },
        onDismiss = { showDelete = false },
        onConfirm = { upTo -> showDelete = false; onDeleteChapters(upTo) },
    )
}

@Composable
private fun DrawerHeader(vm: ReaderViewModel, onClose: () -> Unit, onDelete: () -> Unit, onSwitchNovel: () -> Unit) {
    val c = LocalReaderColors.current
    Column(
        Modifier
            .drawBehind {
                // the few stars of the page's night sky behind the header
                com.scell.novelreader.redesign.data.NightLock.STAR_SPOTS.forEachIndexed { i, (x, y) ->
                    drawCircle(c.accent.copy(alpha = if (i % 3 == 0) 0.5f else 0.25f), (if (i % 5 == 0) 1.4f else 0.8f) * density, androidx.compose.ui.geometry.Offset(size.width * x / 100f, size.height * y / 100f))
                }
            }
            .statusAreaPadding().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ico(Icon.MoonStars, c.accent, 24.dp)
            Spacer(Modifier.width(10.dp))
            Text("Novels", color = c.text, fontFamily = ReaderFonts.newsreader, fontSize = 28.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SquareButton(Icon.Palette, outlined = false, selected = vm.panel == Panel.Theme) { vm.panel = if (vm.panel == Panel.Theme) Panel.None else Panel.Theme }
            // lit while this chapter or anything else in the novel is bookmarked, like the page
            SquareButton(Icon.Bookmark, outlined = false, selected = vm.panel == Panel.Bookmarks || vm.chapterBookmarked || vm.bookmarks.isNotEmpty()) {
                vm.panel = if (vm.panel == Panel.Bookmarks) Panel.None else Panel.Bookmarks
            }
            SquareButton(Icon.Hourglass, outlined = false, selected = vm.panel == Panel.Session || com.scell.novelreader.redesign.data.SessionTimer.armed(vm.session.state)) {
                vm.panel = if (vm.panel == Panel.Session) Panel.None else Panel.Session
            }
            SquareButton(Icon.Trash, outlined = false, enabled = vm.novel != null && vm.chapters.isNotEmpty(), onClick = onDelete)
            SquareButton(Icon.Close, outlined = false, onClick = onClose)
        }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(14.dp))
                .border(BorderStroke(1.dp, c.border), RoundedCornerShape(14.dp))
                .background(c.panel2)
                .clickable(onClick = onSwitchNovel),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Ico(Icon.Planet, c.text, 18.dp)
            Spacer(Modifier.width(10.dp))
            Text("Switch novel", color = c.text, fontFamily = ReaderFonts.ui, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
        vm.novel?.let {
            Spacer(Modifier.height(8.dp))
            Text("Novel: $it", color = c.faint, fontFamily = ReaderFonts.ui, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun SquareButton(icon: Icon, enabled: Boolean = true, selected: Boolean = false, badge: Boolean = false, outlined: Boolean = true, onClick: () -> Unit) {
    val c = LocalReaderColors.current
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .size(40.dp)
            .alpha(if (enabled) 1f else 0.3f)
            .clip(shape)
            .background(if (selected) c.accentSoft else Color.Transparent)
            .border(BorderStroke(1.dp, if (selected) c.accentLine else if (outlined) c.border else Color.Transparent), shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Ico(icon, if (selected) c.accentStrong else c.muted, 20.dp)
        // the small dot on the menu button while there is an update to act on
        if (badge) Box(Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp).size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(c.accent))
    }
}

@Composable
private fun ChapterList(vm: ReaderViewModel, drawerOpen: Boolean, onPick: (Int) -> Unit, onFetch: () -> Unit, modifier: Modifier) {
    val c = LocalReaderColors.current
    var query by remember { mutableStateOf("") }
    val q = query.trim().lowercase()
    // (position in the novel, chapter) of every chapter that matches the search box.
    val shown = remember(vm.chapters, q) {
        vm.chapters.withIndex().filter { q.isEmpty() || it.value.title.lowercase().contains(q) }
    }
    val listState = rememberLazyListState()
    // On opening the menu (and when the chapter changes) bring the current chapter into view, one row of context above it.
    LaunchedEffect(drawerOpen, vm.index, q.isEmpty()) {
        if (drawerOpen && q.isEmpty() && vm.index >= 0) listState.scrollToItem((vm.index - 1).coerceAtLeast(0))
    }

    Column(modifier) {
        Row(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(BorderStroke(1.dp, c.border), RoundedCornerShape(12.dp))
                .background(c.panel2)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Ico(Icon.Search, c.faint, 18.dp)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("Search chapters", color = c.faint, fontFamily = ReaderFonts.ui, fontSize = 16.sp)
                BasicTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    textStyle = TextStyle(color = c.text, fontFamily = ReaderFonts.ui, fontSize = 16.sp),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(c.border))

        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 16.dp)) {
            itemsIndexed(shown, key = { _, iv -> iv.value.filename }) { _, (position, chapter) ->
                ChapterRow(chapter.title, active = position == vm.index) { onPick(position) }
            }
            if (q.isEmpty()) item(key = "fetch") { FetchRow(vm, onFetch) }
        }
    }
}

@Composable
private fun ChapterRow(title: String, active: Boolean, onClick: () -> Unit) {
    val c = LocalReaderColors.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp)
            .clip(shape)
            .then(if (active) Modifier.background(c.accentSoft).border(BorderStroke(1.dp, c.border), shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (active) { CrescentMark(c.accentStrong, 14.dp); Spacer(Modifier.width(10.dp)) }
        Text(
            title,
            color = if (active) c.accentStrong else c.muted,
            fontFamily = ReaderFonts.ui, fontSize = 16.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** "Fetch new chapters" sits after the last chapter. While it runs the row shows how far it is; tapping it brings the progress window back. */
@Composable
private fun FetchRow(vm: ReaderViewModel, onFetch: () -> Unit) {
    val c = LocalReaderColors.current
    val job = vm.job
    val fetching = job != null && job.running && job.kind == "fetch"
    val label = when {
        fetching && job!!.status == "waiting" -> "Waiting for permission\u2026"
        fetching && job!!.count > 0 -> "Fetching\u2026 " + com.scell.novelreader.redesign.data.JobTextBuilder.chaptersWord(job!!.count) + " so far"
        fetching -> "Fetching new chapters\u2026"
        else -> "Fetch new chapters"
    }
    val dash = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .drawBehind {
                drawRoundRect(if (fetching) c.accentLine else c.borderStrong, cornerRadius = CornerRadius(12.dp.toPx()), style = Stroke(1.dp.toPx(), pathEffect = dash))
            }
            .clickable(enabled = vm.novel != null, onClick = onFetch),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Ico(if (fetching) Icon.Reset else Icon.Download, if (fetching) c.accent else c.muted, 18.dp)
        Spacer(Modifier.width(10.dp))
        Text(label, color = if (fetching) c.accent else c.muted, fontFamily = ReaderFonts.ui, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
}

/** The bar above the version number: what the updater is doing, one action button, and the "Update automatically" switch. */
@Composable
private fun UpdateBarView(
    bar: com.scell.novelreader.redesign.data.UpdateBar, auto: Boolean,
    onAction: (String) -> Unit, onAuto: (Boolean) -> Unit, onHide: () -> Unit,
) {
    val c = LocalReaderColors.current
    LaunchedEffect(bar) { if (bar.autoHide) { delay(8000); onHide() } } // "You're up to date" goes away by itself
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).clip(shape).background(c.panel2)
            .border(BorderStroke(1.dp, c.border), shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(bar.text, color = c.text, fontFamily = ReaderFonts.ui, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
            if (bar.actionLabel != null && bar.actionCall != null) DialogButton(bar.actionLabel, primary = true) { onAction(bar.actionCall) }
        }
        bar.progress?.let { pct ->
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(50)).background(c.border)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(pct / 100f).background(c.accent))
            }
        }
        Row(Modifier.fillMaxWidth().clickable { onAuto(!auto) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Update automatically", color = c.muted, fontFamily = ReaderFonts.ui, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
            Box(
                Modifier.size(36.dp, 20.dp).clip(RoundedCornerShape(50)).background(if (auto) c.accentSoft else c.panel2)
                    .border(BorderStroke(1.dp, if (auto) c.accentLine else c.borderStrong), RoundedCornerShape(50)),
                contentAlignment = if (auto) Alignment.CenterEnd else Alignment.CenterStart,
            ) { Box(Modifier.padding(horizontal = 3.dp).size(12.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (auto) c.accentStrong else c.muted)) }
        }
    }
}
