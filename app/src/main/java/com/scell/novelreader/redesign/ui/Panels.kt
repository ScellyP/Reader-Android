package com.scell.novelreader.redesign.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.scell.novelreader.redesign.data.Appearance
import com.scell.novelreader.redesign.data.Bookmark
import com.scell.novelreader.redesign.data.Bookmarks
import com.scell.novelreader.redesign.ui.components.Ico
import com.scell.novelreader.redesign.ui.components.Icon
import com.scell.novelreader.redesign.ui.theme.ColorMath
import com.scell.novelreader.redesign.ui.theme.Hsv
import com.scell.novelreader.redesign.ui.theme.LocalReaderColors
import com.scell.novelreader.redesign.ui.theme.PaletteMath
import com.scell.novelreader.redesign.ui.theme.ReaderFonts
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val SCRIM = Color(0x9E040508)

/**
 * The floating panels the side menu opens (Reading colours, Bookmarks): a card at the top left over a dimmed page,
 * closed by the X, a tap outside, or Back. While a slider in the Reading panel is being dragged everything except
 * that slider fades away, so the page shows through (peek mode, assets/peek-mode.js).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PanelLayer(vm: ReaderViewModel) {
    val panel = vm.panel
    BackHandler(enabled = panel != Panel.None) { vm.closePanels() }
    if (panel == Panel.None) return
    val c = LocalReaderColors.current
    val fade by animateFloatAsState(if (vm.peeking) 0f else 1f, tween(200), label = "peek")
    val statusTop = with(LocalDensity.current) { WindowInsets.statusBarsIgnoringVisibility.getTop(this).toDp() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().alpha(fade).background(SCRIM)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { vm.closePanels() },
        )
        val panelMax = this.maxHeight - statusTop - 60.dp - 24.dp
        val shape = RoundedCornerShape(16.dp)
        Column(
            Modifier
                .padding(top = statusTop + 60.dp, start = 12.dp)
                .widthIn(min = 260.dp, max = 320.dp)
                .heightIn(max = panelMax)
                .align(Alignment.TopStart)
                .shadow(24.dp, shape, clip = false)
                .clip(shape)
                .background(c.panel.copy(alpha = fade))
                .border(BorderStroke(1.dp, c.borderStrong.copy(alpha = fade)), shape)
                .padding(18.dp),
        ) {
            when (panel) {
                Panel.Theme -> ThemePanel(vm)
                Panel.Bookmarks -> BookmarksPanel(vm)
                Panel.Session -> SessionPanel(vm)
                Panel.None -> {}
            }
        }
    }
}

@Composable
private fun PanelTitle(icon: Icon, title: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val c = LocalReaderColors.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Ico(icon, c.accent, 20.dp)
        Spacer(Modifier.width(10.dp))
        Text(title, color = c.text, fontFamily = ReaderFonts.newsreader, fontSize = 20.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        SquareButton(Icon.Close, onClick = onClose)
    }
}

// ---------------------------------------------------------------------------------------------- Reading panel

@Composable
private fun ThemePanel(vm: ReaderViewModel) {
    val c = LocalReaderColors.current
    val a = vm.appearance
    var wheelFor by remember { mutableStateOf<String?>(null) } // "bg" or "text" while the colour wheel is open
    var peekRow by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(peekRow) { vm.peeking = peekRow != null }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { vm.peeking = false } }

    /** Every row except the one being dragged fades out in peek mode. */
    @Composable
    fun Peekable(id: String, content: @Composable () -> Unit) {
        val alpha by animateFloatAsState(if (peekRow != null && peekRow != id) 0f else 1f, tween(200), label = "row")
        Box(Modifier.alpha(alpha)) { content() }
    }

    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Peekable("title") { PanelTitle(Icon.Palette, "Reading", onClose = { vm.closePanels() }) }

        Peekable("preset") {
            ThemeRow("Preset") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PresetButton("Dark", ThemePresets.matches(a, "dark")) { vm.setReadingColors(ThemePresets.DARK_BG, ThemePresets.DARK_TEXT, "dark") }
                    PresetButton("Light", ThemePresets.matches(a, "light")) { vm.setReadingColors(ThemePresets.LIGHT_BG, ThemePresets.LIGHT_TEXT, "light") }
                }
            }
        }
        Peekable("bg") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeRow("Page") { ColorButton(a.readBg) { wheelFor = "bg" } }
                RecentColors(vm.recentBg, a.readBg) { hex -> vm.setReadingColors(hex, a.readText, "custom"); vm.remember("bg", hex) }
            }
        }
        Peekable("text") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeRow("Text") { ColorButton(a.readText) { wheelFor = "text" } }
                RecentColors(vm.recentText, a.readText) { hex -> vm.setReadingColors(a.readBg, hex, "custom"); vm.remember("text", hex) }
            }
        }
        Peekable("lineHeight") {
            ThemeRow("Line height") {
                ThemeSlider(a.lineHeight.toFloat(), 1.2f, 2.6f, 13, onPeek = { peekRow = if (it) "lineHeight" else null }) { v ->
                    vm.updateAppearance { it.copy(lineHeight = (v * 10).roundToInt() / 10.0) }
                }
            }
        }
        Peekable("letterSpacing") {
            ThemeRow("Letter spacing") {
                ThemeSlider(a.letterSpacing.toFloat(), -0.5f, 3f, 34, onPeek = { peekRow = if (it) "letterSpacing" else null }) { v ->
                    vm.updateAppearance { it.copy(letterSpacing = (v * 10).roundToInt() / 10.0) }
                }
            }
        }
        Peekable("flip") {
            ThemeRow("Page turn") {
                ThemeSlider(a.flipDuration.toFloat(), 200f, 3000f, 55, onPeek = { peekRow = if (it) "flip" else null }) { v ->
                    vm.updateAppearance { it.copy(flipDuration = ((v / 50f).roundToInt() * 50)) }
                }
            }
        }
        Peekable("smart") { ThemeRow("Smart scroll") { ThemeSwitch(a.smartScroll) { on -> vm.updateAppearance { it.copy(smartScroll = on) } } } }
        Peekable("audioKeys") { ThemeRow("Volume keys in audio player") { ThemeSwitch(a.audioVolumeKeys) { on -> vm.updateAppearance { it.copy(audioVolumeKeys = on) } } } }
        Peekable("volumeScroll") { ThemeRow("Volume button scroll") { ThemeSwitch(a.volumeScroll) { on -> vm.updateAppearance { it.copy(volumeScroll = on) } } } }
        Peekable("brightness") { ThemeRow("Adaptive brightness") { ThemeSwitch(a.adaptiveBrightness) { on -> vm.updateAppearance { it.copy(adaptiveBrightness = on) } } } }
        Peekable("tapScroll") {
            // The fixed line count only matters when smart scroll is off, so it is greyed out, not hidden.
            Box(Modifier.alpha(if (a.smartScroll) 0.4f else 1f)) {
                ThemeRow("Tap scroll") {
                    ThemeSlider(a.tapScrollLines.toFloat(), 3f, 30f, 26, enabled = !a.smartScroll, onPeek = { peekRow = if (it) "tapScroll" else null }) { v ->
                        vm.updateAppearance { it.copy(tapScrollLines = v.roundToInt()) }
                    }
                }
            }
        }
        Peekable("reset") { GhostButton("Reset to default", Icon.Reset) { vm.resetReadingSettings() } }
        // The faint moon: a hidden test run of the night lock (nothing is saved).
        Peekable("moonTest") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).clickable { vm.closePanels(); vm.lock.startTest() },
                    contentAlignment = Alignment.Center,
                ) { Ico(Icon.Moon, c.faint.copy(alpha = 0.45f), 14.dp) }
            }
        }
    }

    wheelFor?.let { which ->
        val isBg = which == "bg"
        ColorWheelDialog(
            title = if (isBg) "Page colour" else "Text colour",
            initialHex = if (isBg) a.readBg else a.readText,
            onCancel = { wheelFor = null },
            onDone = { hex ->
                wheelFor = null
                if (hex.equals(if (isBg) a.readBg else a.readText, ignoreCase = true)) return@ColorWheelDialog
                if (isBg) vm.setReadingColors(hex, a.readText, "custom") else vm.setReadingColors(a.readBg, hex, "custom")
                vm.remember(if (isBg) "bg" else "text", hex)
            },
        )
    }
}

@Composable
private fun ThemeRow(label: String, control: @Composable () -> Unit) {
    val c = LocalReaderColors.current
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, color = c.muted, fontFamily = ReaderFonts.ui, fontSize = 14.sp)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { control() }
    }
}

@Composable
private fun PresetButton(label: String, pressed: Boolean, onClick: () -> Unit) {
    val c = LocalReaderColors.current
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.height(38.dp).clip(shape)
            .background(if (pressed) c.accent else c.panel2)
            .border(BorderStroke(1.dp, if (pressed) c.accent else c.borderStrong), shape)
            .clickable(onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (pressed) c.accentInk else c.muted, fontFamily = ReaderFonts.ui, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun ColorButton(hex: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.size(48.dp, 34.dp).clip(shape)
            .background(Color(PaletteMath.parseHex(hex)))
            .border(BorderStroke(1.dp, Color(0xFF4A5167)), shape)
            .clickable(onClick = onClick),
    )
}

@Composable
private fun RecentColors(list: List<String>, current: String, onPick: (String) -> Unit) {
    if (list.isEmpty()) return
    val c = LocalReaderColors.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        list.forEach { hex ->
            val isCurrent = hex.equals(current, ignoreCase = true)
            Box(
                Modifier.size(28.dp).clip(CircleShape)
                    .background(Color(PaletteMath.parseHex(hex)))
                    .border(BorderStroke(2.dp, if (isCurrent) c.accent else c.borderStrong), CircleShape)
                    .clickable { onPick(hex) },
            )
        }
    }
}

@Composable
private fun ThemeSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    val c = LocalReaderColors.current
    val x by animateFloatAsState(if (on) 20f else 0f, tween(260), label = "switch")
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.size(50.dp, 30.dp).clip(shape)
            .background(if (on) Color(0x47E8A83E) else c.panel2)
            .border(BorderStroke(1.dp, if (on) c.accent else Color(0xFF4A5167)), shape)
            .clickable { onChange(!on) },
    ) {
        Box(
            Modifier.offset { IntOffset((3.dp.toPx() + x.dp.toPx()).roundToInt(), 3.dp.toPx().roundToInt()) }
                .size(22.dp).clip(CircleShape).background(if (on) c.accentStrong else c.muted),
        )
    }
}

@Composable
private fun ThemeSlider(value: Float, min: Float, max: Float, steps: Int, enabled: Boolean = true, onPeek: (Boolean) -> Unit, onChange: (Float) -> Unit) {
    val c = LocalReaderColors.current
    val source = remember { MutableInteractionSource() }
    val dragged by source.collectIsDraggedAsState()
    val pressed by source.collectIsPressedAsState()
    LaunchedEffect(dragged, pressed) { onPeek(dragged || pressed) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { onPeek(false) } }
    Slider(
        value = value.coerceIn(min, max), onValueChange = onChange, valueRange = min..max, steps = steps, enabled = enabled,
        interactionSource = source,
        colors = SliderDefaults.colors(
            thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = c.border,
            activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun GhostButton(label: String, icon: Icon, onClick: () -> Unit) {
    val c = LocalReaderColors.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().height(44.dp).clip(shape).border(BorderStroke(1.dp, c.border), shape).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Ico(icon, c.muted, 18.dp)
        Spacer(Modifier.width(8.dp))
        Text(label, color = c.muted, fontFamily = ReaderFonts.ui, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

// ---------------------------------------------------------------------------------------------- colour wheel

/**
 * The colour wheel sheet (assets/color-wheel.js): hue is the angle, saturation the distance from the centre, a
 * brightness slider, a hex box, and Cancel / Done. Nothing changes in the app while you pick; only Done applies it.
 */
@Composable
fun ColorWheelDialog(title: String, initialHex: String, onCancel: () -> Unit, onDone: (String) -> Unit) {
    val c = LocalReaderColors.current
    var hsv by remember { mutableStateOf(ColorMath.rgbToHsv(ColorMath.parseHex6(initialHex) ?: 0xFF000000.toInt())) }
    var hexText by remember { mutableStateOf(ColorMath.toHex(ColorMath.hsvToRgb(hsv.h, hsv.s, hsv.v))) }
    val currentRgb = ColorMath.hsvToRgb(hsv.h, hsv.s, hsv.v)
    fun setHsv(next: Hsv) { hsv = next; hexText = ColorMath.toHex(ColorMath.hsvToRgb(next.h, next.s, next.v)) }

    Dialog(onDismissRequest = onCancel) {
        val shape = RoundedCornerShape(20.dp)
        Column(
            Modifier.fillMaxWidth().clip(shape).background(c.panel).border(BorderStroke(1.dp, c.borderStrong), shape).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = c.text, fontFamily = ReaderFonts.newsreader, fontSize = 20.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Box(Modifier.size(28.dp).clip(CircleShape).background(Color(currentRgb)).border(BorderStroke(1.dp, c.borderStrong), CircleShape))
            }
            Wheel(hsv, onChange = { setHsv(it) })
            LabeledSlider("Saturation", hsv.s.toFloat(), Brush.horizontalGradient(listOf(Color(ColorMath.hsvToRgb(hsv.h, 0.0, hsv.v)), Color(ColorMath.hsvToRgb(hsv.h, 1.0, hsv.v))))) { setHsv(hsv.copy(s = it.toDouble())) }
            LabeledSlider("Brightness", hsv.v.toFloat(), Brush.horizontalGradient(listOf(Color.Black, Color(ColorMath.hsvToRgb(hsv.h, hsv.s, 1.0))))) { setHsv(hsv.copy(v = it.toDouble())) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val boxShape = RoundedCornerShape(10.dp)
                BasicTextField(
                    value = hexText,
                    onValueChange = { t ->
                        hexText = t.take(7)
                        ColorMath.parseHex6(hexText)?.let { rgb ->
                            val next = ColorMath.rgbToHsv(rgb)
                            hsv = Hsv(if (next.s > 0) next.h else hsv.h, next.s, next.v)
                        }
                    },
                    singleLine = true, cursorBrush = SolidColor(c.accent),
                    textStyle = TextStyle(color = c.text, fontFamily = ReaderFonts.ui, fontSize = 15.sp),
                    modifier = Modifier.weight(1f).clip(boxShape).border(BorderStroke(1.dp, c.border), boxShape).padding(horizontal = 12.dp, vertical = 11.dp),
                )
                DialogButton("Cancel", primary = false, onClick = onCancel)
                DialogButton("Done", primary = true) { onDone(ColorMath.toHex(currentRgb)) }
            }
        }
    }
}

@Composable
private fun Wheel(hsv: Hsv, onChange: (Hsv) -> Unit) {
    val c = LocalReaderColors.current
    val latest = androidx.compose.runtime.rememberUpdatedState(hsv)
    val hues = remember { (0..6).map { Color(ColorMath.hsvToRgb(it * 60.0, 1.0, 1.0)) } }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.size(240.dp).pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun pick(pos: Offset) {
                        val r = size.width / 2f
                        onChange(ColorMath.wheelPoint(pos.x - r, pos.y - size.height / 2f, r, latest.value))
                    }
                    pick(down.position)
                    down.consume()
                    do {
                        val event = awaitPointerEvent()
                        val ch = event.changes.firstOrNull { it.id == down.id }
                        if (ch != null && ch.pressed) { pick(ch.position); ch.consume() }
                    } while (event.changes.any { it.pressed })
                }
            },
        ) {
            val radius = size.width / 2f
            drawCircle(Brush.sweepGradient(hues, center))
            drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), center = center, radius = radius))
            drawCircle(Color.Black.copy(alpha = (1f - hsv.v.toFloat()).coerceIn(0f, 1f))) // the brightness slider darkens the wheel
            val a = Math.toRadians(hsv.h)
            val marker = Offset(center.x + (cos(a) * hsv.s * radius).toFloat(), center.y + (sin(a) * hsv.s * radius).toFloat())
            drawCircle(Color(ColorMath.hsvToRgb(hsv.h, hsv.s, hsv.v)), 11.dp.toPx(), marker)
            drawCircle(Color.White, 11.dp.toPx(), marker, style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
        }
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, track: Brush, onChange: (Float) -> Unit) {
    val c = LocalReaderColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, color = c.muted, fontFamily = ReaderFonts.ui, fontSize = 13.sp, modifier = Modifier.width(84.dp))
        Box(Modifier.weight(1f).height(28.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(track))
            Slider(
                value = value, onValueChange = onChange,
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun DialogButton(label: String, primary: Boolean, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val c = LocalReaderColors.current
    val shape = RoundedCornerShape(12.dp)
    val bg = if (primary && enabled) (if (danger) c.danger.copy(alpha = 0.2f) else c.accentSoft) else Color.Transparent
    val line = if (primary && enabled) (if (danger) c.danger else c.accentLine) else c.border
    val fg = if (!enabled) c.faint else if (primary) (if (danger) c.danger else c.accentStrong) else c.muted
    Box(
        Modifier.height(44.dp).clip(shape).background(bg).border(BorderStroke(1.dp, line), shape)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = fg, fontFamily = ReaderFonts.ui, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
}

// ---------------------------------------------------------------------------------------------- bookmarks

@Composable
private fun BookmarksPanel(vm: ReaderViewModel) {
    val c = LocalReaderColors.current
    val bookmarked = vm.chapterBookmarked
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PanelTitle(Icon.Bookmark, "Bookmarks", onClose = { vm.closePanels() })
        val shape = RoundedCornerShape(12.dp)
        Row(
            Modifier.fillMaxWidth().clip(shape)
                .background(if (bookmarked) c.accentSoft else Color.Transparent)
                .border(BorderStroke(1.dp, if (bookmarked) c.accentLine else c.border), shape)
                .clickable(enabled = vm.chapter != null) { vm.toggleChapterBookmark() }
                .padding(horizontal = 12.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Ico(Icon.Bookmark, if (bookmarked) c.accentStrong else c.text, 18.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                if (bookmarked) "Bookmarked" else "Bookmark this chapter",
                color = if (bookmarked) c.accentStrong else c.text, fontFamily = ReaderFonts.ui, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
            )
        }
        if (vm.bookmarks.isEmpty()) {
            Text(
                "Nothing saved yet. Bookmark a chapter above, or press and hold any paragraph while reading to save that exact spot.",
                color = c.muted, fontFamily = ReaderFonts.ui, fontSize = 13.sp, lineHeight = 19.sp,
            )
        } else {
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(vm.bookmarks, key = { it.type + "|" + it.filename + "|" + (it.paragraphIndex ?: -1) }) { b ->
                    BookmarkRow(b, onOpen = { vm.jumpToBookmark(b) }, onRemove = { vm.removeBookmark(b) })
                }
            }
        }
    }
}

@Composable
private fun BookmarkRow(b: Bookmark, onOpen: () -> Unit, onRemove: () -> Unit) {
    val c = LocalReaderColors.current
    Row(
        Modifier.fillMaxWidth().padding(bottom = 2.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onOpen)
            .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Ico(if (b.isChapter) Icon.Book else Icon.Paragraph, c.accent, 16.dp)
        Text(Bookmarks.label(b), color = c.text, fontFamily = ReaderFonts.ui, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Box(Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onRemove), contentAlignment = Alignment.Center) { Ico(Icon.Close, c.faint, 14.dp) }
    }
}
