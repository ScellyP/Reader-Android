package com.scell.novelreader.redesign.data

/**
 * The faceted shattered glass of the Moonlit Lock: a port of buildGeometry and its triangulation in
 * assets/shatter-glass.js. Built in a fixed 360 x 800 space (the drawing scales it to the screen), with every random
 * number drawn in the same order, so a seed gives the same shards as the page. StrictMath is used because it matches
 * the JavaScript engine's trigonometry bit for bit, which keeps the triangulation identical.
 */
class ShardImpact(val x: Double, val y: Double, val power: Double, var delay: Double)
class ShardCrack(val x0: Double, val y0: Double, val x1: Double, val y1: Double, val t0: Double, val a: Double, val w: Double)
class Shard(
    val x0: Double, val y0: Double, val x1: Double, val y1: Double, val x2: Double, val y2: Double,
    val area: Double, val t0: Double,
    val gx0: Double, val gy0: Double, val gx1: Double, val gy1: Double,
    val l0: Double, val l1: Double, val a0: Double, val a1: Double,
    /** Which edge gets a pale highlight (0..2), or -1. */
    val hl: Int, val ha: Double,
)
class Shatter(val impacts: List<ShardImpact>, val shards: List<Shard>, val cracks: List<ShardCrack>, val points: Int)

object ShatterGeometry {
    const val VW = 360.0
    const val VH = 800.0
    private const val REACH = 400.0
    private const val REACH_CRACK = 640.0
    const val FADE = 0.14

    private class Tri(val a: Int, val b: Int, val c: Int, val x: Double, val y: Double, val r: Double)

    private fun clamp(v: Double, lo: Double, hi: Double) = if (v < lo) lo else if (v > hi) hi else v
    private fun round(v: Double) = Math.floor(v + 0.5).toInt()

    /** Bowyer-Watson Delaunay triangulation; returns index triples. */
    private fun triangulate(pts: List<DoubleArray>): List<IntArray> {
        val n = pts.size
        var minX = 1e9; var minY = 1e9; var maxX = -1e9; var maxY = -1e9
        for (p in pts) {
            if (p[0] < minX) minX = p[0]
            if (p[0] > maxX) maxX = p[0]
            if (p[1] < minY) minY = p[1]
            if (p[1] > maxY) maxY = p[1]
        }
        val dm = maxOf(maxX - minX, maxY - minY) * 20
        val mx = (minX + maxX) / 2
        val my = (minY + maxY) / 2
        val v = ArrayList(pts)
        v.add(doubleArrayOf(mx - dm, my - dm)); v.add(doubleArrayOf(mx, my + dm)); v.add(doubleArrayOf(mx + dm, my - dm))

        fun mk(a: Int, b: Int, c: Int): Tri {
            val ax = v[a][0]; val ay = v[a][1]; val bx = v[b][0]; val by = v[b][1]; val cx = v[c][0]; val cy = v[c][1]
            var d = 2 * (ax * (by - cy) + bx * (cy - ay) + cx * (ay - by))
            if (Math.abs(d) < 1e-9) d = 1e-9
            val a2 = ax * ax + ay * ay; val b2 = bx * bx + by * by; val c2 = cx * cx + cy * cy
            val ux = (a2 * (by - cy) + b2 * (cy - ay) + c2 * (ay - by)) / d
            val uy = (a2 * (cx - bx) + b2 * (ax - cx) + c2 * (bx - ax)) / d
            return Tri(a, b, c, ux, uy, (ax - ux) * (ax - ux) + (ay - uy) * (ay - uy))
        }

        var tris = listOf(mk(n, n + 1, n + 2))
        for (i in 0 until n) {
            val px = v[i][0]; val py = v[i][1]
            val keep = ArrayList<Tri>()
            val edges = LinkedHashMap<Long, IntArray>()
            for (t in tris) {
                val dx = px - t.x; val dy = py - t.y
                if (dx * dx + dy * dy < t.r) {
                    for (e in arrayOf(intArrayOf(t.a, t.b), intArrayOf(t.b, t.c), intArrayOf(t.c, t.a))) {
                        val a = e[0]; val b = e[1]
                        val key = if (a < b) a.toLong() * 100_000 + b else b.toLong() * 100_000 + a
                        if (edges.containsKey(key)) edges.remove(key) else edges[key] = e
                    }
                } else keep.add(t)
            }
            for (ed in edges.values) keep.add(mk(ed[0], ed[1], i))
            tris = keep
        }
        return tris.filter { it.a < n && it.b < n && it.c < n }.map { intArrayOf(it.a, it.b, it.c) }
    }

    /** The lock's settings: four impacts landing one after another, at most 650 shards. */
    fun build(seed: Int, density: Double = 1.0, impactCount: Int = 4, maxFacets: Int = 650, stagger: Boolean = true): Shatter {
        val random = GlassRandom(seed)
        fun rng() = random.next()
        val nImp = impactCount.coerceIn(1, 5)

        val anchors = arrayOf(4.0 to 300.0, 356.0 to 175.0, 225.0 to 8.0, 130.0 to 790.0, 352.0 to 600.0)
        val impacts = ArrayList<ShardImpact>()
        for (i in 0 until nImp) {
            val x = anchors[i].first + (rng() - 0.5) * 36
            val y = anchors[i].second + (rng() - 0.5) * 60
            impacts.add(ShardImpact(x, y, 190 + rng() * 150, 0.0))
        }
        val span = if (stagger) 0.5 else 0.78
        if (stagger) {
            val order = IntArray(nImp) { it }
            for (i in nImp - 1 downTo 1) {
                val j = Math.floor(rng() * (i + 1)).toInt()
                val t = order[i]; order[i] = order[j]; order[j] = t
            }
            for (i in 0 until nImp) impacts[i].delay = order[i] * (0.36 / maxOf(1, nImp - 1))
        }

        val points = ArrayList<DoubleArray>()
        fun add(x: Double, y: Double, minD: Double) {
            if (x < -70 || x > VW + 70 || y < -70 || y > VH + 70) return
            val m2 = minD * minD
            for (p in points) {
                val dx = p[0] - x; val dy = p[1] - y
                if (dx * dx + dy * dy < m2) return
            }
            points.add(doubleArrayOf(x, y))
        }

        // outer margin ring, so the visible rectangle is fully covered
        val m = 60.0
        add(-m, -m, 1.0); add(VW + m, -m, 1.0); add(VW + m, VH + m, 1.0); add(-m, VH + m, 1.0)
        var x = 70.0
        while (x < VW) { add(x, -m + rng() * 14, 20.0); add(x, VH + m - rng() * 14, 20.0); x += 110 + rng() * 40 }
        var y = 90.0
        while (y < VH) { add(-m + rng() * 14, y, 20.0); add(VW + m - rng() * 14, y, 20.0); y += 120 + rng() * 50 }

        // dense rings around each impact: small shards near the core, bigger further out
        for (im in impacts) {
            add(im.x, im.y, 0.1)
            var r = 5 + rng() * 4
            var k = 0
            while (r < im.power * 1.7) {
                val cnt = maxOf(4, round((5 + k * 0.7) * density))
                val off = rng() * 6.2832
                for (j in 0 until cnt) {
                    val a = off + ((j + (rng() - 0.5) * 0.75) / cnt) * 6.2832
                    val rr = r * (0.75 + rng() * 0.5)
                    add(im.x + StrictMath.cos(a) * rr, im.y + StrictMath.sin(a) * rr, maxOf(3.5, r * 0.3))
                }
                r *= 1.36 + rng() * 0.18
                k++
            }
        }

        // long wandering, branching cracks (they also seed triangulation points)
        val cracks = ArrayList<ShardCrack>()
        fun ray(im: ShardImpact, ox: Double, oy: Double, ang: Double, len: Double, depth: Int, travel0: Double) {
            var cx = ox; var cy = oy; var a = ang; var travel = 0.0
            while (travel < len) {
                val step = 26 + rng() * 80 * (1 + travel / 380)
                a += (rng() - 0.5) * 0.4
                val nx = cx + StrictMath.cos(a) * step
                val ny = cy + StrictMath.sin(a) * step
                val d0 = travel0 + travel
                travel += step
                cracks.add(
                    ShardCrack(
                        cx, cy, nx, ny,
                        maxOf(0.0, im.delay + clamp(d0 / REACH_CRACK, 0.0, 1.0) * (if (stagger) 0.45 else 0.7) - 0.04),
                        clamp(0.7 * StrictMath.exp(-(travel0 + travel) / 420) + 0.05, 0.05, 0.75) * (if (depth > 0) 0.65 else 1.0),
                        if (depth > 0) 0.7 else 1.0,
                    ),
                )
                cx = nx; cy = ny
                if (depth == 0) add(cx, cy, 11.0)
                if (depth < 2 && travel > 40 && rng() < 0.2) {
                    val turn = a + (if (rng() < 0.5) -1 else 1) * (0.45 + rng() * 0.6)
                    val length = (len - travel) * (0.25 + rng() * 0.35) + 30
                    ray(im, cx, cy, turn, length, depth + 1, travel0 + travel)
                }
                if (cx < -90 || cx > VW + 90 || cy < -90 || cy > VH + 90) break
            }
        }
        for (im in impacts) {
            val nRays = round((6 + rng() * 4) * (0.7 + density * 0.3))
            val gaps = DoubleArray(nRays)
            var sum = 0.0
            for (j in 0 until nRays) { val g = StrictMath.pow(rng(), 1.5) + 0.25; gaps[j] = g; sum += g }
            var ang = rng() * 6.2832
            for (j in 0 until nRays) {
                ang += (gaps[j] / sum) * 6.2832
                ray(im, im.x, im.y, ang, 240 + rng() * 640, 0, 0.0)
            }
        }

        // sparse background points: large facets far from the impacts
        y = -30.0
        while (y < VH + 30) {
            x = -30.0
            while (x < VW + 30) {
                val px = x + rng() * 90
                val py = y + rng() * 90
                add(px, py, 38.0)
                x += 105
            }
            y += 105
        }

        val tones = doubleArrayOf(54.0, 64.0, 78.0, 94.0, 114.0, 142.0, 178.0)
        var shards = ArrayList<Shard>()
        for (t in triangulate(points)) {
            val a = points[t[0]]; val b = points[t[1]]; val c = points[t[2]]
            val mx = (a[0] + b[0] + c[0]) / 3
            val my = (a[1] + b[1] + c[1]) / 3
            if (mx < -15 || mx > VW + 15 || my < -15 || my > VH + 15) continue
            val area = Math.abs((b[0] - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (b[1] - a[1])) / 2
            if (area < 1.5) continue
            var glow = 0.0
            var reveal = 1e9
            for (im in impacts) {
                val dx = mx - im.x; val dy = my - im.y
                val d = Math.sqrt(dx * dx + dy * dy)
                val tr = im.delay + clamp(d / REACH, 0.0, 1.0) * span
                if (tr < reveal) reveal = tr
                glow += StrictMath.exp(-d / (im.power * 0.62))
            }
            glow = minOf(glow, 1.2)
            val r1 = rng(); val r2 = rng()
            val ti = Math.floor(r1 * r2 * 5.2 + glow * 3.2 + rng() * 1.2).toInt()
            val tone = tones[minOf(tones.size - 1, ti)]
            val alpha = 0.17 + (ti / 6.0) * 0.26 + rng() * 0.05
            val s0 = Math.floor(rng() * 3).toInt()
            val vs = arrayOf(a, b, c)
            val v0 = vs[s0]; val v1 = vs[(s0 + 1) % 3]; val v2 = vs[(s0 + 2) % 3]
            val t0 = reveal + rng() * 0.04
            val hl = if (rng() < 0.24 + glow * 0.25) Math.floor(rng() * 3).toInt() else -1
            val ha = 0.3 + glow * 0.35 + rng() * 0.2
            shards.add(
                Shard(
                    a[0], a[1], b[0], b[1], c[0], c[1], area, t0,
                    v0[0], v0[1], (v1[0] + v2[0]) / 2, (v1[1] + v2[1]) / 2,
                    tone * 1.05, tone * 0.95, alpha, alpha, hl, ha,
                ),
            )
        }
        // over budget: drop the smallest (they are the sub-pixel ones near the cores)
        if (shards.size > maxFacets) {
            val scored = shards.map { it to it.area * (0.6 + rng() * 0.8) }
            shards = ArrayList(scored.sortedByDescending { it.second }.take(maxFacets).map { it.first })
        }
        return Shatter(impacts, shards.sortedByDescending { it.area }, cracks, points.size)
    }
}
