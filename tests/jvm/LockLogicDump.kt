// Plain-JVM dump for tests/compose-lock.test.js: runs the Moonlit Lock logic (NightLock.kt, MoonPhase.kt, MoonPuzzles.kt,
// GlassGeometry.kt) on the inputs in a file and prints one line per input, so the test can compare them with what the
// page's own moon-lock.js / moon-puzzles.js / reader.js answer for the same inputs.
//   kotlinc app/src/main/java/com/scell/novelreader/redesign/data/{NightLock,MoonPhase,MoonPuzzles,GlassGeometry}.kt \
//           tests/jvm/LockLogicDump.kt -include-runtime -d /tmp/lock.jar
package com.scell.novelreader.redesign

import com.scell.novelreader.redesign.data.FlipState
import com.scell.novelreader.redesign.data.GlassGeometry
import com.scell.novelreader.redesign.data.GlassRandom
import com.scell.novelreader.redesign.data.MoonPhase
import com.scell.novelreader.redesign.data.MoonPuzzles
import com.scell.novelreader.redesign.data.NightLock
import com.scell.novelreader.redesign.data.SessionState
import com.scell.novelreader.redesign.data.SessionTimer
import com.scell.novelreader.redesign.data.ShatterGeometry
import com.scell.novelreader.redesign.data.SlideState
import java.io.File

private fun f6(d: Double) = "%.6f".format(d)

fun main(args: Array<String>) {
    val out = StringBuilder()
    File(args[0]).readLines().filter { it.isNotBlank() }.forEach { line ->
        val p = line.split(" ")
        when (p[0]) {
            "clock" -> out.append(SessionTimer.formatClock(p[1].toLong())).append('\n')
            "hms" -> out.append(SessionTimer.hms(p[1].toInt()).let { "${it.first},${it.second},${it.third}" }).append('\n')
            "pointer" -> out.append(SessionTimer.pointerToValue(p[1].toFloat(), p[2].toFloat(), p[3].toInt())).append('\n')
            // session <mode> <HH:MM|-> <remainingMs> <running> <dialSeconds>
            "session" -> {
                val st = SessionState(p[1], p[2].takeIf { it != "-" } ?: "", 0, p[3].toLong(), p[4] == "1")
                out.append("${SessionTimer.armed(st)}|${SessionTimer.startLabel(st)}|${SessionTimer.status(st, p[5].toInt())}").append('\n')
            }
            // shatter <seed>
            "shatter" -> {
                val g = ShatterGeometry.build(p[1].toInt())
                out.append("points=${g.points}|shards=${g.shards.size}|cracks=${g.cracks.size}")
                out.append("|imp=").append(g.impacts.joinToString(";") { "${f6(it.x)},${f6(it.y)},${f6(it.power)},${f6(it.delay)}" })
                out.append("|shardsum=").append(f6(g.shards.sumOf { it.x0 + it.y0 + it.x1 + it.y1 + it.x2 + it.y2 + it.area + it.t0 + it.gx0 + it.gy1 + it.l0 + it.a0 + it.hl + it.ha }))
                out.append("|cracksum=").append(f6(g.cracks.sumOf { it.x0 + it.y0 + it.x1 + it.y1 + it.t0 + it.a + it.w }))
                val f = g.shards[g.shards.size / 2]
                out.append("|mid=${f6(f.x0)},${f6(f.y0)},${f6(f.t0)},${f.hl}").append('\n')
            }
            "window" -> out.append(NightLock.minutesLeft(p[1].toInt(), p[2].toInt())).append('\n')
            "fmt" -> out.append(NightLock.formatClockTime12(p[1])).append('\n')
            "opens" -> out.append(NightLock.opensText(p[1].toInt())).append('\n')
            "cheat" -> out.append(NightLock.isCheatDay(p[1].toInt(), p[2].toInt(), p[3].toInt(), p[4].toInt())).append(',').append(NightLock.localKey(p[1].toInt(), p[2].toInt(), p[3].toInt())).append('\n')
            "tap" -> { val t = NightLock.advanceTap(p[1].toInt(), p[2].toInt()); out.append("${t.count},${t.target},${f6(t.progress.toDouble())},${t.phaseIndex},${t.done}").append('\n') }
            "target" -> out.append(NightLock.randomTarget(p[1].toLong())).append('\n')
            "star" -> {
                val i = p[1].toInt()
                out.append(NightLock.isStarHit(NightLock.STAR_SPOTS[i], p[2].toFloat(), p[3].toFloat(), p[4].toFloat(), p[5].toFloat(), p[6].toFloat(), p[7].toFloat())).append('\n')
            }
            "spots" -> out.append(NightLock.STAR_SPOTS.joinToString(";") { "${it.first},${it.second}" }).append('\n')
            "phase" -> {
                val i = MoonPhase.info(p[1].toLong())
                out.append("${f6(i.fraction)},${f6(i.illumination)},${i.index},${i.name},${i.waxing}").append('\n')
            }
            "path" -> out.append(MoonPhase.phasePath(p[1].toInt(), p[2].toDouble(), p[3].toDouble(), p[4].toDouble())).append('\n')
            "pathat" -> out.append(MoonPhase.phasePathAt(p[1].toDouble(), p[2].toDouble(), p[3].toDouble(), p[4].toDouble())).append('\n')
            "litpath" -> out.append(MoonPuzzles.moonLitPath(p[1].toInt())).append('\n')
            // slide <seed> <moves...>
            "slide" -> {
                val rnd = GlassRandom(p[1].toInt())
                var s = MoonPuzzles.slideMake { rnd.next() } as SlideState
                val start = s.tiles.joinToString("")
                var legal = 0
                p.drop(2).forEach { m -> MoonPuzzles.slideMove(s, m.toInt())?.let { s = it; legal++ } }
                out.append("$start|${MoonPuzzles.slideDistance(SlideState(s.tiles, 0))}|${s.tiles.joinToString("")}|${s.moves}|$legal|${MoonPuzzles.solved(s)}|${MoonPuzzles.status(s)}").append('\n')
            }
            // flip <seed> <moves...>
            "flip" -> {
                val rnd = GlassRandom(p[1].toInt())
                var s = MoonPuzzles.flipMake { rnd.next() } as FlipState
                val start = s.pile.joinToString("")
                val min = MoonPuzzles.flipMinMoves(s)
                p.drop(2).forEach { m -> MoonPuzzles.flipApply(s, m.toInt())?.let { s = it } }
                out.append("$start|$min|${s.pile.joinToString("")}|${s.moves}|${MoonPuzzles.solved(s)}|${MoonPuzzles.status(s)}").append('\n')
            }
            "pick" -> { val rnd = GlassRandom(p[1].toInt()); out.append(MoonPuzzles.pickType({ rnd.next() }, p.getOrNull(2)?.takeIf { it != "-" })).append('\n') }
            // glass <w> <h> <seed> <progress...>
            "glass" -> {
                val g = GlassGeometry.generate(p[1].toDouble(), p[2].toDouble(), p[3].toInt())
                val sb = StringBuilder()
                sb.append("webs=").append(g.webs.joinToString(";") { "${f6(it.cx)},${f6(it.cy)},${f6(it.rmax)},${f6(it.delay)},${it.side},${it.stagger}" })
                sb.append("|segs=${g.segs.size}|facets=${g.facets.size}")
                sb.append("|segsum=").append(f6(g.segs.sumOf { it.a.x + it.a.y + it.b.x + it.b.y + it.cp.x + it.cp.y + it.start + it.end + it.seed }))
                sb.append("|facetsum=").append(f6(g.facets.sumOf { f -> f.points.sumOf { it.toDouble() } + f.cx + f.cy + f.at + f.level + f.seed + f.tilt + f.pushX + f.pushY }))
                val s0 = g.segs.first(); val f0 = g.facets.first()
                sb.append("|seg0=${f6(s0.cp.x)},${f6(s0.cp.y)},${f6(s0.start)},${f6(s0.end)}|facet0=${f6(f0.at)},${f0.level},${f6(f0.tilt)}")
                for (q in p.drop(4)) {
                    val pr = q.toDouble()
                    sb.append("|p$q=${GlassGeometry.visibleSegmentCount(g, pr)},${GlassGeometry.visibleFacetCount(g, pr)},${f6(GlassGeometry.renderProgress(pr))},${f6(GlassGeometry.fillOpacity(pr))}," +
                        "${f6(GlassGeometry.strokeScale(pr))},${f6(GlassGeometry.shakeAmplitude(pr))},${f6(GlassGeometry.crackFraction(g.segs[g.segs.size / 2], pr))}," +
                        "${f6(GlassGeometry.facetOpacity(g.facets[g.facets.size / 2], pr, true))},${f6(GlassGeometry.facetOpacity(g.facets[g.facets.size / 2], pr, false))}," +
                        g.webs.joinToString("/") { w -> GlassGeometry.impactFlash(w, pr).let { "${f6(it.progress)}:${f6(it.radius)}:${f6(it.opacity)}" } })
                }
                out.append(sb).append('\n')
            }
        }
    }
    print(out)
}
