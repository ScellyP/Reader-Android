package com.scell.novelreader.redesign.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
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

enum class Icon { Menu, ChevronLeft, ChevronRight, ChevronDown, Plus, Minus, Search, Download, Close, Trash, Moon, Planet, Switch, Palette, Bookmark, Hourglass, Reset, Book, Paragraph }

/**
 * The page's line icons, drawn on a 24x24 grid with a round 1.8 stroke (the .ico style in index.html).
 * Drawing them here avoids pulling in the large material-icons-extended library.
 */
@Composable
fun Ico(icon: Icon, color: Color, size: Dp = 20.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val k = this.size.width / 24f
        val stroke = Stroke(width = 1.8f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * k, y * k)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, p(x1, y1), p(x2, y2), strokeWidth = stroke.width, cap = StrokeCap.Round)
        fun poly(vararg pts: Float, close: Boolean = false) {
            val path = Path().apply {
                moveTo(pts[0] * k, pts[1] * k)
                for (i in 2 until pts.size step 2) lineTo(pts[i] * k, pts[i + 1] * k)
                if (close) close()
            }
            drawPath(path, color, style = stroke)
        }
        when (icon) {
            Icon.Menu -> { line(4f, 7f, 20f, 7f); line(4f, 12f, 20f, 12f); line(4f, 17f, 20f, 17f) }
            Icon.ChevronLeft -> poly(15f, 5f, 8f, 12f, 15f, 19f)
            Icon.ChevronRight -> poly(9f, 5f, 16f, 12f, 9f, 19f)
            Icon.ChevronDown -> poly(6f, 9f, 12f, 15f, 18f, 9f)
            Icon.Plus -> { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) }
            Icon.Minus -> line(5f, 12f, 19f, 12f)
            Icon.Search -> { drawCircle(color, 6f * k, p(11f, 11f), style = stroke); line(15.5f, 15.5f, 20f, 20f) }
            Icon.Download -> { line(12f, 4f, 12f, 15f); poly(7f, 10.5f, 12f, 15.5f, 17f, 10.5f); line(5f, 20f, 19f, 20f) }
            Icon.Close -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
            Icon.Trash -> {
                line(4f, 7f, 20f, 7f); poly(9f, 7f, 9f, 4.5f, 15f, 4.5f, 15f, 7f)
                poly(6f, 7f, 7f, 20f, 17f, 20f, 18f, 7f); line(10f, 11f, 10f, 16f); line(14f, 11f, 14f, 16f)
            }
            Icon.Moon -> crescent(color, k)
            Icon.Planet -> {
                drawCircle(color, 5f * k, p(12f, 12f), style = stroke)
                drawPath(Path().apply { moveTo(3f * k, 14.5f * k); cubicTo(8f * k, 11f * k, 16f * k, 9f * k, 21f * k, 9.5f * k) }, color, style = stroke)
            }
            Icon.Switch -> { poly(4f, 9f, 19f, 9f); poly(15f, 5f, 19f, 9f, 15f, 13f); poly(20f, 15f, 5f, 15f); poly(9f, 11f, 5f, 15f, 9f, 19f) }
            Icon.Palette -> {
                drawCircle(color, 8.5f * k, p(12f, 12f), style = stroke)
                for ((x, y) in listOf(8f to 10f, 12f to 7.5f, 16f to 10f)) drawCircle(color, 1.1f * k, p(x, y))
            }
            Icon.Bookmark -> poly(7f, 4f, 17f, 4f, 17f, 20f, 12f, 16f, 7f, 20f, close = true)
            Icon.Reset -> {
                drawArc(color, startAngle = -50f, sweepAngle = 290f, useCenter = false, topLeft = p(5f, 5f), size = Size(14f * k, 14f * k), style = stroke)
                poly(15.5f, 2.5f, 19f, 5.5f, 15f, 8f)
            }
            Icon.Book -> { poly(6f, 4f, 18f, 4f, 18f, 20f, 6f, 20f, close = true); line(9.5f, 4f, 9.5f, 20f); line(12.5f, 9f, 15.5f, 9f) }
            Icon.Paragraph -> {
                drawArc(color, startAngle = 90f, sweepAngle = 180f, useCenter = false, topLeft = p(6f, 4f), size = Size(8f * k, 8f * k), style = stroke)
                line(10f, 4f, 17f, 4f); line(10f, 12f, 12f, 12f); line(12f, 4f, 12f, 20f); line(16f, 4f, 16f, 20f)
            }
            Icon.Hourglass -> {
                line(7f, 4f, 17f, 4f); line(7f, 20f, 17f, 20f)
                poly(7f, 4f, 7f, 7.5f, 12f, 12f, 7f, 16.5f, 7f, 20f); poly(17f, 4f, 17f, 7.5f, 12f, 12f, 17f, 16.5f, 17f, 20f)
            }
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
