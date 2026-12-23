package com.scell.novelreader.redesign.ui.lock

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import com.scell.novelreader.redesign.data.Glass
import com.scell.novelreader.redesign.data.GlassGeometry
import com.scell.novelreader.redesign.data.GlassSeg

/**
 * Draws the cracking glass over the lock at [progress] (0 whole .. 1 shattered): the shards catching the light,
 * the cracks running out from the four impacts, the flash at each impact, and at the very end the whole pane
 * turning solid. The geometry is in dp (the page works in CSS pixels). It never takes touches.
 */
@Composable
fun GlassOverlay(glass: Glass, progress: () -> Float, modifier: Modifier) {
    // the shard outlines never change, so their paths are built once
    val shards = remember(glass) {
        glass.facets.map { f ->
            Path().apply {
                moveTo(f.points[0], f.points[1]); lineTo(f.points[2], f.points[3]); lineTo(f.points[4], f.points[5]); close()
            }
        }
    }
    val crack = remember { Path() }
    Canvas(modifier) {
        val p = GlassGeometry.renderProgress(progress().toDouble())
        if (p <= 0) return@Canvas
        val k = density
        scale(k, k, pivot = Offset.Zero) {
            glass.facets.forEachIndexed { i, f ->
                if (p <= f.at) return@forEachIndexed
                val alpha = GlassGeometry.facetOpacity(f, p, true).toFloat()
                if (alpha <= 0.004f) return@forEachIndexed
                val color = Color.White.copy(alpha = alpha)
                if (f.tilt == 0.0 && f.pushX == 0.0) {
                    drawPath(shards[i], color)
                } else {
                    translate(f.pushX.toFloat(), f.pushY.toFloat()) {
                        rotate(Math.toDegrees(f.tilt).toFloat(), pivot = Offset(f.cx.toFloat(), f.cy.toFloat())) { drawPath(shards[i], color) }
                    }
                }
            }
            val width = (0.9 * GlassGeometry.strokeScale(p)).toFloat()
            val shadow = Color.Black.copy(alpha = 0.45f)
            val line = Color.White.copy(alpha = 0.82f)
            for (seg in glass.segs) {
                val t = GlassGeometry.crackFraction(seg, p)
                if (t <= 0) continue
                partial(crack, seg, t.toFloat())
                translate(0.9f, 0.9f) { drawPath(crack, shadow, style = Stroke(width)) }
                drawPath(crack, line, style = Stroke(width * 0.75f))
            }
            for (web in glass.webs) {
                val flash = GlassGeometry.impactFlash(web, p)
                if (flash.progress <= 0) continue
                val center = Offset(web.cx.toFloat(), web.cy.toFloat())
                drawCircle(Color.White.copy(alpha = (flash.opacity * 0.5).toFloat()), flash.radius.toFloat(), center)
                drawCircle(Color.White.copy(alpha = flash.opacity.toFloat()), flash.radius.toFloat() * 0.35f, center)
            }
        }
        val solid = GlassGeometry.fillOpacity(p).toFloat()
        if (solid > 0f) drawRect(Color.White.copy(alpha = solid))
    }
}

/** The first [t] of the crack's curve (de Casteljau split of the quadratic). */
private fun partial(path: Path, s: GlassSeg, t: Float) {
    val ax = s.a.x.toFloat(); val ay = s.a.y.toFloat()
    val cx = s.cp.x.toFloat(); val cy = s.cp.y.toFloat()
    val bx = s.b.x.toFloat(); val by = s.b.y.toFloat()
    path.reset()
    path.moveTo(ax, ay)
    if (t >= 1f) {
        path.quadraticBezierTo(cx, cy, bx, by)
        return
    }
    val qx = ax + (cx - ax) * t; val qy = ay + (cy - ay) * t
    val rx = cx + (bx - cx) * t; val ry = cy + (by - cy) * t
    path.quadraticBezierTo(qx, qy, qx + (rx - qx) * t, qy + (ry - qy) * t)
}
