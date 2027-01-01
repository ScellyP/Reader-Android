package com.scell.novelreader.redesign.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class Icon { MoonStars, Menu, ChevronLeft, ChevronRight, ChevronDown, Plus, Minus, Search, Download, Close, Trash, Moon, Planet, Switch, Palette, Bookmark, Hourglass, Reset, Book, Paragraph }

/** Each icon's outline and filled parts, copied from the <symbol>s in assets/index.html (24 x 24). */
private val PAGE_ICONS: Map<Icon, Pair<String, String>> = mapOf(
    Icon.Menu to (
        "M4.5 7h15M4.5 12h15M4.5 17h9" to
            ""
        ),
    Icon.ChevronLeft to (
        "m14.5 6-6 6 6 6" to
            ""
        ),
    Icon.ChevronRight to (
        "m9.5 6 6 6-6 6" to
            ""
        ),
    Icon.ChevronDown to (
        "m6 9 6 6 6-6" to
            ""
        ),
    Icon.Plus to (
        "M12 6v12M6 12h12" to
            ""
        ),
    Icon.Minus to (
        "M6 12h12" to
            ""
        ),
    Icon.Search to (
        "M4.5 11A6.5 6.5 0 1 0 17.5 11A6.5 6.5 0 1 0 4.5 11Z|m20 20-4.2-4.2" to
            ""
        ),
    Icon.Download to (
        "M12 4.5v10.2M7.6 10.4 12 14.8l4.4-4.4M5 19.5h14" to
            ""
        ),
    Icon.Close to (
        "m6.5 6.5 11 11M17.5 6.5l-11 11" to
            ""
        ),
    Icon.Trash to (
        "M5 7h14M9.5 7V5h5v2M7 7l.8 12.2h8.4L17 7" to
            ""
        ),
    Icon.Moon to (
        "M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5Z" to
            ""
        ),
    Icon.MoonStars to (
        "M19 14.2A7.2 7.2 0 0 1 9.8 5a7.2 7.2 0 1 0 9.2 9.2Z|M17.5 3.5c.25 1.9.75 2.4 2.7 2.7-1.95.25-2.45.75-2.7 2.7-.25-1.95-.75-2.45-2.7-2.7 1.95-.3 2.45-.8 2.7-2.7Z" to
            ""
        ),
    Icon.Planet to (
        "M7 12A5 5 0 1 0 17 12A5 5 0 1 0 7 12Z M2.865 16.067A10 3.3 -24 1 0 21.135 7.933A10 3.3 -24 1 0 2.865 16.067Z" to
            ""
        ),
    Icon.Switch to (
        "M7 12A5 5 0 1 0 17 12A5 5 0 1 0 7 12Z M2.865 16.067A10 3.3 -24 1 0 21.135 7.933A10 3.3 -24 1 0 2.865 16.067Z" to
            ""
        ),
    Icon.Palette to (
        "M12 3.5a8.5 8.5 0 1 0 0 17c1.1 0 1.8-.8 1.8-1.7 0-.5-.2-.8-.4-1.1-.3-.3-.5-.7-.5-1.2 0-.9.7-1.6 1.6-1.6H16a4.5 4.5 0 0 0 4.5-4.5C20.5 6.5 16.7 3.5 12 3.5Z" to
            "M6.7 11.4A0.9 0.9 0 1 0 8.5 11.4A0.9 0.9 0 1 0 6.7 11.4Z M9.3 7.6A0.9 0.9 0 1 0 11.1 7.6A0.9 0.9 0 1 0 9.3 7.6Z M13.7 7.6A0.9 0.9 0 1 0 15.5 7.6A0.9 0.9 0 1 0 13.7 7.6Z"
        ),
    Icon.Bookmark to (
        "M6.5 4.5h11a1 1 0 0 1 1 1v14.2a.5.5 0 0 1-.8.4L12 15.5l-5.7 4.6a.5.5 0 0 1-.8-.4V5.5a1 1 0 0 1 1-1Z" to
            ""
        ),
    Icon.Hourglass to (
        "M6.5 3.5h11M6.5 20.5h11|M8 3.5c0 4 2.2 5.4 4 8.5-1.8 3.1-4 4.5-4 8.5M16 3.5c0 4-2.2 5.4-4 8.5 1.8 3.1 4 4.5 4 8.5" to
            ""
        ),
    Icon.Reset to (
        "M4.5 12a7.5 7.5 0 1 0 2.4-5.5|M4.5 4.5v4h4" to
            ""
        ),
    Icon.Book to (
        "M12 6.5C10.4 5.2 8 4.5 4.5 4.5v13c3.5 0 5.9.7 7.5 2 1.6-1.3 4-2 7.5-2v-13c-3.5 0-5.9.7-7.5 2Z|M12 6.5v13" to
            ""
        ),
    Icon.Paragraph to (
        "M13 4.5v15M17 4.5v15|M17 4.5H9.5a3.5 3.5 0 0 0 0 7H13" to
            ""
        ),
)

/** One of the page's line icons: a round 1.75 stroke, like the .ico style in index.html. */
@Composable
fun Ico(icon: Icon, color: Color, size: Dp = 20.dp, modifier: Modifier = Modifier) {
    val (outline, filled) = remember(icon) {
        val (s, f) = PAGE_ICONS.getValue(icon)
        // each shape of the symbol is parsed on its own ("|" between them)
        fun parse(d: String) = d.split('|').filter { it.isNotBlank() }.map { PathParser().parsePathString(it.trim()).toPath() }
        parse(s) to parse(f)
    }
    Canvas(modifier.size(size)) {
        val k = this.size.width / 24f
        scale(k, k, pivot = Offset.Zero) {
            outline.forEach { drawPath(it, color, style = Stroke(width = 1.75f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
            filled.forEach { drawPath(it, color, style = Fill) }
        }
    }
}

// The filled crescent that the page uses for its moon badge and the version footer.
private val CRESCENT = "M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5Z"

private fun DrawScope.crescent(color: Color, k: Float) {
    val path = PathParser().parsePathString(CRESCENT).toPath()
    scale(k, k, pivot = Offset.Zero) { drawPath(path, color, style = Fill) }
}

/** The small crescent used before the version number. */
@Composable
fun CrescentMark(color: Color, size: Dp = 11.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) { crescent(color, this.size.width / 24f) }
}

private val ORNAMENT_PATHS = listOf(
    "M4.5 6.5h33a.5.5 0 0 1 0 1h-33a.5.5 0 0 1 0-1Z",
    "M82.5 6.5h33a.5.5 0 0 1 0 1h-33a.5.5 0 0 1 0-1Z",
    "M52 3a5 5 0 1 0 0 8 4 4 0 0 1 0-8Z",
    "M68 3a5 5 0 1 1 0 8 4 4 0 0 0 0-8Z",
    "M60 1.5c.4 3.3 1.2 4.1 4.5 4.5-3.3.4-4.1 1.2-4.5 4.5-.4-3.3-1.2-4.1-4.5-4.5 3.3-.4 4.1-1.2 4.5-4.5Z",
)

/** The crescent-and-star rule under the chapter title and above the Previous/Next buttons (120 x 14, half transparent). */
@Composable
fun Ornament(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(120.dp, 14.dp)) {
        val k = this.size.width / 120f
        scale(k, k, pivot = Offset.Zero) {
            ORNAMENT_PATHS.forEach { d -> drawPath(PathParser().parsePathString(d).toPath(), color.copy(alpha = color.alpha * 0.5f), style = Fill) }
        }
    }
}
