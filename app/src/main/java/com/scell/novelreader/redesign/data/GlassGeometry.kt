package com.scell.novelreader.redesign.data

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The random numbers behind the cracked glass (rngFor in assets/moon-lock.js, a "mulberry32"): the same seed gives the same cracks. */
class GlassRandom(seed: Int) {
    private var a = seed
    fun next(): Double {
        a += 0x6d2b79f5
        var t = a
        t = (t xor (t ushr 15)) * (t or 1)
        t = t xor (t + (t xor (t ushr 7)) * (t or 61))
        return ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL) / 4294967296.0
    }
}

class GlassPoint(val x: Double, val y: Double)
class GlassWeb(val cx: Double, val cy: Double, val rmax: Double, val delay: Double, val side: String, val stagger: Int)
class GlassSeg(val a: GlassPoint, val b: GlassPoint, val cp: GlassPoint, val start: Double, val end: Double, val seed: Double)
class GlassFacet(
    val points: FloatArray, val cx: Double, val cy: Double, val at: Double, val level: Int, val seed: Double,
    val tilt: Double, val pushX: Double, val pushY: Double,
)
class Glass(val w: Double, val h: Double, val webs: List<GlassWeb>, val segs: List<GlassSeg>, val facets: List<GlassFacet>)

/**
 * The cracking glass over the lock: four impacts, one on each edge, each sending 26 rays and rings of cracks across
 * the screen, plus the little triangular shards between them. Port of generateGlass and the helpers around it in
 * assets/moon-lock.js; every random number is drawn in the same order, so a seed gives the same glass as the page.
 */
object GlassGeometry {
    private const val RAY_COUNT = 26

    fun generate(w: Double, h: Double, seed: Int): Glass {
        val rnd = GlassRandom(seed)
        val webs = ArrayList<GlassWeb>()
        val segs = ArrayList<GlassSeg>()
        val facets = ArrayList<GlassFacet>()
        val order = mutableListOf(0, 1, 2, 3)
        for (i in order.size - 1 downTo 1) {
            val j = floor(rnd.next() * (i + 1)).toInt()
            val t = order[i]; order[i] = order[j]; order[j] = t
        }
        // side, inward angle; the position draws happen in cx-then-cy order like the page's closures
        val sides = listOf("top", "right", "bottom", "left")
        val inwardAngles = listOf(90.0, 180.0, 270.0, 0.0)

        for (wi in 0 until 4) {
            val cx: Double
            val cy: Double
            when (wi) {
                0 -> { cx = w * (.3 + rnd.next() * .4); cy = 3 + rnd.next() * 5 }
                1 -> { cx = w - 3 - rnd.next() * 5; cy = h * (.3 + rnd.next() * .4) }
                2 -> { cx = w * (.3 + rnd.next() * .4); cy = h - 3 - rnd.next() * 5 }
                else -> { cx = 3 + rnd.next() * 5; cy = h * (.3 + rnd.next() * .4) }
            }
            val inward = inwardAngles[wi]
            val rmax = hypot(max(cx, w - cx), max(cy, h - cy)) * 1.14
            val delay = order[wi] * .18
            webs.add(GlassWeb(cx, cy, rmax, delay, sides[wi], order[wi]))

            val radii = ArrayList<Double>()
            var r = 12.0
            while (r < rmax) {
                radii.add(r)
                r += if (r < 64) r * (.3 + rnd.next() * .2) else 56 + rnd.next() * 24
            }
            radii.add(rmax)

            val rings = ArrayList<List<GlassPoint?>>()
            for (ri in radii.indices) {
                val pts = ArrayList<GlassPoint?>()
                for (ray in 0 until RAY_COUNT) {
                    var angle = inward - 100 + (200.0 / (RAY_COUNT - 1)) * ray + (rnd.next() - .5) * 4
                    if (ri > 0) angle += (rnd.next() - .5) * 12
                    val rad = radii[ri] * (.88 + rnd.next() * .24)
                    val x = cx + rad * cos(angle * PI / 180)
                    val y = cy + rad * sin(angle * PI / 180)
                    pts.add(if (x < 0 || x > w || y < 0 || y > h) null else GlassPoint(x, y))
                }
                rings.add(pts)
            }

            fun add(a: GlassPoint?, b: GlassPoint?) {
                if (a == null || b == null) return
                val dx = b.x - a.x
                val dy = b.y - a.y
                val len = hypot(dx, dy)
                if (len < 3) return
                val bend = (rnd.next() - .5) * min(16.0, len * .22)
                val cp = GlassPoint((a.x + b.x) / 2 - dy / len * bend, (a.y + b.y) / 2 + dx / len * bend)
                val ra = hypot(a.x - cx, a.y - cy)
                val rb = hypot(b.x - cx, b.y - cy)
                val rIn = min(ra, rb)
                val rOut = max(ra, rb)
                val span = (1 - delay) * .94
                val start = min(.97, delay + span * rIn / rmax)
                val end = min(1.0, max(start + .01, start + span * max(rOut - rIn, .05 * rmax) / rmax))
                segs.add(GlassSeg(a, b, cp, start, end, rnd.next()))
            }

            fun addFacet(a: GlassPoint?, b: GlassPoint?, c: GlassPoint?) {
                if (a == null || b == null || c == null) return
                val reach = max(hypot(a.x - cx, a.y - cy), max(hypot(b.x - cx, b.y - cy), hypot(c.x - cx, c.y - cy)))
                val span = (1 - delay) * .94
                val fx = (a.x + b.x + c.x) / 3
                val fy = (a.y + b.y + c.y) / 3
                val level = floor(rnd.next() * 3).toInt()
                val seedValue = rnd.next()
                val roll = rnd.next()
                val spin = rnd.next() - .5
                val kick = .6 + rnd.next() * 1.4
                val tilted = roll < .18
                val away = atan2(fy - cy, fx - cx)
                // About 1 in 5 shards is displaced: tilted up to ~8 degrees and nudged away from the impact.
                facets.add(
                    GlassFacet(
                        floatArrayOf(a.x.toFloat(), a.y.toFloat(), b.x.toFloat(), b.y.toFloat(), c.x.toFloat(), c.y.toFloat()),
                        fx, fy, min(.98, delay + span * reach / rmax), level, seedValue,
                        if (tilted) spin * .28 else 0.0,
                        if (tilted) cos(away) * kick else 0.0,
                        if (tilted) sin(away) * kick else 0.0,
                    ),
                )
            }

            for (ri in rings.indices) for (ray in 0 until RAY_COUNT) {
                if (ri > 0) add(rings[ri - 1][ray], rings[ri][ray])
                if (ray > 0 && rnd.next() < .4) add(rings[ri][ray - 1], rings[ri][ray])
                if (ri > 0 && ray > 0 && rnd.next() < .14) add(rings[ri - 1][ray - 1], rings[ri][ray])
                if (ri < rings.size - 1 && ray < RAY_COUNT - 1) {
                    val a = rings[ri][ray]
                    val b = rings[ri + 1][ray]
                    val c = rings[ri + 1][ray + 1]
                    val d = rings[ri][ray + 1]
                    addFacet(a, b, c); addFacet(a, c, d)
                }
            }
        }
        return Glass(w, h, webs, segs, facets)
    }

    // ---- how the glass looks at a given progress (0 = whole, 1 = fully shattered) ----

    fun clamp(n: Double) = max(0.0, min(1.0, n))
    fun crackFraction(seg: GlassSeg, p: Double): Double { val t = clamp((p - seg.start) / max(1e-6, seg.end - seg.start)); return 1 - (1 - t) * (1 - t) }
    fun fillOpacity(p: Double): Double { val t = clamp((p - .82) / .18); return t * t * (3 - 2 * t) }
    /** Redraws are limited to 40 visual steps. */
    fun renderProgress(p: Double): Double = if (p >= 1) 1.0 else floor(clamp(p) * 40) / 40
    fun strokeScale(p: Double): Double = 1 + 1.2 * clamp(p)
    fun facetOpacity(f: GlassFacet, p: Double, dark: Boolean): Double {
        val pop = clamp((p - f.at) / .075)
        return (if (dark) doubleArrayOf(.09, .16, .23) else doubleArrayOf(.07, .13, .19))[f.level] * (1 - Math.pow(1 - pop, 3.0)) * (1 - fillOpacity(p))
    }
    fun visibleSegmentCount(g: Glass, p: Double): Int = g.segs.count { crackFraction(it, p) > 0 }
    fun visibleFacetCount(g: Glass, p: Double): Int = g.facets.count { p > it.at }
    /** (fill, crack) colours once the glass is gone: white over a dark page, black over a light one. */
    fun terminalPalette(dark: Boolean): Pair<String, String> = if (dark) "#fff" to "#000" else "#000" to "#fff"
    fun shakeAmplitude(p: Double): Double = 2 + 10 * clamp(p)
    class Flash(val progress: Double, val radius: Double, val opacity: Double)
    fun impactFlash(web: GlassWeb, p: Double): Flash {
        val g = clamp((p - web.delay) / (1 - web.delay))
        return Flash(g, 5 + 19 * g, .16 + .74 * (1 - g))
    }
}
