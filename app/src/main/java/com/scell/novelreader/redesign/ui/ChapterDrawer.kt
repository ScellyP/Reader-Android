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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
 * The side menu: novel name, search, the chapter list, "Fetch new chapters", the version. A phone-style drawer
 * (88% of the width, at most 350dp) that slides in over a dimmed page and closes on a swipe to the left.
 *
 * The theme, bookmarks and reading-session buttons belong to later stages; they are drawn (disabled) so the
 * header looks the same.
 */
@Composable
fun ChapterDrawer(
    open: Boolean,
    vm: ReaderViewModel,
    appVersion: String,
    onClose: () -> Unit,
    onFetch: () -> Unit,
    onDeleteChapters: (upTo: Int) -> Unit,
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
            DrawerHeader(vm, onClose = onClose, onDelete = { showDelete = true }, onSwitchNovel = { vm.libraryOpen = true; onClose() })
            ChapterList(vm, open, onPick = { vm.openChapter(it); onClose() }, onFetch = onFetch, modifier = Modifier.weight(1f))
            Row(
                Modifier.fillMaxWidth().drawBehind { drawLine(c.border, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(size.width, 0f), 1.dp.toPx()) }.padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                CrescentMark(c.faint)
                Spacer(Modifier.width(8.dp))
                Text(appVersion, color = c.faint, fontFamily = ReaderFonts.ui, fontSize = 12.sp, letterSpacing = 0.4.sp)
            }
        }
    }

    if (showDelete) DeleteChaptersDialog(
        chapters = vm.chapters.size,
        onDismiss = { showDelete = false },
        onConfirm = { upTo -> showDelete = false; onDeleteChapters(upTo) },
    )
}

@Composable
private fun DrawerHeader(vm: ReaderViewModel, onClose: () -> Unit, onDelete: () -> Unit, onSwitchNovel: () -> Unit) {
    val c = LocalReaderColors.current
    Column(Modifier.statusAreaPadding().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ico(Icon.Moon, c.muted, 26.dp)
            Spacer(Modifier.width(10.dp))
            Text("Novels", color = c.text, fontFamily = ReaderFonts.newsreader, fontSize = 28.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SquareButton(Icon.Palette, enabled = false) {}   // theme panel: a later stage
            SquareButton(Icon.Bookmark, enabled = false) {}  // bookmarks: a later stage
            SquareButton(Icon.Hourglass, enabled = false) {} // reading session: a later stage
            SquareButton(Icon.Trash, enabled = vm.novel != null && vm.chapters.isNotEmpty(), onClick = onDelete)
            SquareButton(Icon.Close, onClick = onClose)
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
fun SquareButton(icon: Icon, enabled: Boolean = true, selected: Boolean = false, onClick: () -> Unit) {
    val c = LocalReaderColors.current
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier
            .size(40.dp)
            .alpha(if (enabled) 1f else 0.3f)
            .clip(shape)
            .background(if (selected) c.accentSoft else Color.Transparent)
            .border(BorderStroke(1.dp, if (selected) c.accentLine else c.border), shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Ico(icon, if (selected) c.accentStrong else c.muted, 20.dp) }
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

/** "Fetch new chapters" sits after the last chapter, like the last row of the list on the page. */
@Composable
private fun FetchRow(vm: ReaderViewModel, onFetch: () -> Unit) {
    val c = LocalReaderColors.current
    val job = vm.job
    val busy = job?.running == true
    val label = when {
        busy && job?.status == "waiting" -> "Waiting for permission\u2026"
        busy -> "Fetching\u2026"
        job != null && job.kind == "fetch" && job.status == "failed" -> "Fetch failed: tap to retry"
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
                drawRoundRect(c.borderStrong, cornerRadius = CornerRadius(12.dp.toPx()), style = Stroke(1.dp.toPx(), pathEffect = dash))
            }
            .clickable(enabled = !busy && vm.novel != null, onClick = onFetch),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Ico(Icon.Download, c.muted, 18.dp)
        Spacer(Modifier.width(10.dp))
        Text(label, color = c.muted, fontFamily = ReaderFonts.ui, fontSize = 16.sp, fontWeight = FontWeight.Medium)
    }
    if (job != null && job.message.isNotEmpty() && (busy || job.status == "failed")) {
        Text(job.message, color = c.faint, fontFamily = ReaderFonts.ui, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp))
    }
}

/** "Delete chapters": takes the number of the last chapter to remove (everything up to it goes). */
@Composable
private fun DeleteChaptersDialog(chapters: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    val c = LocalReaderColors.current
    var text by remember { mutableStateOf("") }
    val upTo = text.trim().toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.panel2,
        titleContentColor = c.text,
        textContentColor = c.muted,
        title = { Text("Delete chapters", fontFamily = ReaderFonts.newsreader, fontSize = 22.sp) },
        text = {
            Column {
                Text(
                    "Deletes every chapter up to and including this number from the novel's folder ($chapters chapters now). This cannot be undone.",
                    fontFamily = ReaderFonts.ui, fontSize = 14.sp,
                )
                Spacer(Modifier.height(12.dp))
                BasicTextField(
                    value = text, onValueChange = { text = it.filter(Char::isDigit).take(6) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = TextStyle(color = c.text, fontFamily = ReaderFonts.ui, fontSize = 18.sp),
                    cursorBrush = SolidColor(c.accent),
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(BorderStroke(1.dp, c.border), RoundedCornerShape(10.dp)).padding(12.dp)) {
                            if (text.isEmpty()) Text("Last chapter number", color = c.faint, fontFamily = ReaderFonts.ui, fontSize = 16.sp)
                            inner()
                        }
                    },
                )
            }
        },
        confirmButton = { TextButton(enabled = upTo != null && upTo > 0, onClick = { upTo?.let(onConfirm) }) { Text("Delete", color = if (upTo != null && upTo > 0) c.danger else c.faint) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.muted) } },
    )
}
