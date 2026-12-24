package com.scell.novelreader.redesign.ui.lock

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import com.scell.novelreader.redesign.data.Shatter
import com.scell.novelreader.redesign.data.ShatterGeometry

private val EDGE = Color(0xFF12141A)
private val HIGHLIGHT = Color(0xFFDFE5F5)
private val BEVEL = Color(0xFFE8EDFF)

private fun tone(l: Double, a: Double) = Color(
    (l * 0.93).toInt().coerceIn(0, 255), (l * 0.97).toInt().coerceIn(0, 255), (l * 1.07).toInt().coerceIn(0, 255),
    (a.coerceIn(0.0, 0.88) * 255).toInt(),
)

private class ShardArt(val outline: Path, val brush: Brush, val highlight: Pair<Offset, Offset>?)

/**
 * Draws the faceted glass (the _draw step of assets/shatter-glass.js) at [progress], 0 whole to 1 shattered: a slight
 * dimming, translucent shards with dark edges and a few pale ones, the long cracks, the flash at each impact, and over
 * the last 18% the whole pane turning white. It never takes touches.
 */
@Composable
fun GlassOverlay(glass: Shatter, progress: () -> Float, modifier: Modifier) {
    // shapes and gradients never change, so they are built once
    val art = remember(glass) {
        glass.shards.map { f ->
            val a = Offset(f.x0.toFloat(), f.y0.toFloat())
            val b = Offset(f.x1.toFloat(), f.y1.toFloat())
            val c = Offset(f.x2.toFloat(), f.y2.toFloat())
            ShardArt(
                Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); close() },
                Brush.linearGradient(
                    listOf(tone(f.l0, f.a0), tone(f.l1, f.a1)),
                    start = Offset(f.gx0.toFloat(), f.gy0.toFloat()), end = Offset(f.gx1.toFloat(), f.gy1.toFloat()),
                ),
                when (f.hl) { 0 -> a to b; 1 -> b to c; 2 -> c to a; else -> null },
            )
        }
    }
    Canvas(modifier) {
        val p = progress().toDouble().coerceIn(0.0, 1.0)
        val t = (p / 0.82).coerceIn(0.0, 1.0)
        if (t <= 0) return@Canvas
        val ft = ((p - 0.82) / 0.18).coerceIn(0.0, 1.0)
        val fill = (ft * ft * (3 - 2 * ft)).toFloat()
        val keep = 1f - fill
        val vw = ShatterGeometry.VW.toFloat()
        val vh = ShatterGeometry.VH.toFloat()
        val sx = size.width / vw
        val sy = size.height / vh
        val k = (size.width / density / vw + size.height / density / vh) / 2 // dp per virtual unit
        val lw = 0.8f / k
        scale(sx, sy, pivot = Offset.Zero) {
            drawRect(
                Brush.radialGradient(
                    90f / 520f to Color(4, 5, 8, 15), 1f to Color(2, 3, 6, 51),
                    center = Offset(vw / 2, vh / 2), radius = 520f,
                ),
                size = Size(vw, vh), alpha = minOf(1.0, t / 0.35).toFloat(),
            )
            if (fill > 0f) drawRect(Color.White, size = Size(vw, vh), alpha = fill)

            glass.shards.forEachIndexed { i, f ->
                val a = minOf(1.0, (t - f.t0) / ShatterGeometry.FADE).toFloat()
                if (a <= 0f) return@forEachIndexed
                drawPath(art[i].outline, art[i].brush, alpha = a * keep)
                drawPath(art[i].outline, EDGE, alpha = a * 0.7f * keep, style = Stroke(lw * 1.25f))
            }
            glass.shards.forEachIndexed { i, f ->
                val edge = art[i].highlight ?: return@forEachIndexed
                val a = minOf(1.0, (t - f.t0) / ShatterGeometry.FADE)
                if (a <= 0) return@forEachIndexed
                drawLine(HIGHLIGHT, edge.first, edge.second, strokeWidth = lw * 0.9f, alpha = (a * f.ha).toFloat().coerceIn(0f, 1f) * keep)
            }
            // long cracks: a dark groove and a thin pale bevel beside it
            val off = 0.5f / k
            for (s in glass.cracks) {
                val ra = minOf(1.0, (t - s.t0) / 0.06)
                if (ra <= 0) continue
                val a = Offset(s.x0.toFloat(), s.y0.toFloat())
                val b = Offset(s.x1.toFloat(), s.y1.toFloat())
                drawLine(Color.Black, a, b, strokeWidth = lw * 1.7f * s.w.toFloat(), alpha = (ra * s.a * 0.35).toFloat() * keep)
                drawLine(BEVEL, a + Offset(off, off), b + Offset(off, off), strokeWidth = lw * 0.6f * s.w.toFloat(), alpha = (ra * s.a * 0.4).toFloat() * keep)
            }
            // a brief flash where each impact lands
            if (t < 1.2 && fill <= 0.5f) {
                for (im in glass.impacts) {
                    val fl = 1 - (t - im.delay) / 0.2
                    if (fl <= 0 || fl > 1) continue
                    val center = Offset(im.x.toFloat(), im.y.toFloat())
                    drawCircle(
                        Brush.radialGradient(listOf(Color.White.copy(alpha = (0.5 * fl * fl).toFloat() * keep), Color.Transparent), center = center, radius = 150f),
                        radius = 150f, center = center, blendMode = BlendMode.Plus,
                    )
                }
            }
        }
    }
}
