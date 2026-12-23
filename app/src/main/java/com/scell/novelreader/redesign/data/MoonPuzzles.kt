package com.scell.novelreader.redesign.data

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor

sealed class PuzzleState { abstract val moves: Int }

/** Tile v (1..8) shows moon phase v - 1; 0 is the gap. */
data class SlideState(val tiles: List<Int>, override val moves: Int) : PuzzleState()

/** The stack of discs, pile[0] on top. */
data class FlipState(val pile: List<Int>, override val moves: Int) : PuzzleState()

/**
 * The Moonlit Lock's two click-only puzzles (assets/moon-puzzles.js): Phase Slide (the 8-puzzle with the eight moon
 * phases as tiles) and Moon Flip (pancake sorting). Every generator builds a puzzle that can always be solved and is
 * hard enough to be worth solving. [rnd] is any source of numbers in [0, 1), so tests can use a seeded one.
 */
object MoonPuzzles {

    val IDS = listOf("slide", "flip")

    fun title(id: String) = if (id == "slide") "Phase Slide" else "Moon Flip"

    fun rule(id: String) =
        if (id == "slide") "Slide the moons into the order shown, with the gap in the last corner."
        else "Tap a disc to flip it and all the discs above it. Narrowest on top, widest at the bottom."

    fun status(s: PuzzleState): String = when (s) {
        is SlideState -> "${s.moves} slides"
        is FlipState -> "${s.moves} flips"
    }

    private fun int(rnd: () -> Double, lo: Int, hi: Int) = lo + floor(rnd() * (hi - lo + 1)).toInt()
    private fun <T> pick(rnd: () -> Double, list: List<T>): T = list[floor(rnd() * list.size).toInt()]
    private fun shuffle(rnd: () -> Double, list: List<Int>): List<Int> {
        val a = list.toMutableList()
        for (i in a.size - 1 downTo 1) {
            val j = floor(rnd() * (i + 1)).toInt()
            val t = a[i]; a[i] = a[j]; a[j] = t
        }
        return a
    }

    /** A random puzzle type, never the one just shown. */
    fun pickType(rnd: () -> Double, avoid: String?): String = pick(rnd, IDS.filter { it != avoid })

    fun make(id: String, rnd: () -> Double): PuzzleState = if (id == "slide") slideMake(rnd) else flipMake(rnd)

    fun solved(s: PuzzleState): Boolean = when (s) {
        is SlideState -> s.tiles == SLIDE_DONE
        is FlipState -> s.pile.withIndex().all { (i, v) -> v == i + 1 }
    }

    // ---- the moon pictures ----

    val MOON_NAMES = listOf("New moon", "Waxing crescent", "First quarter", "Waxing gibbous", "Full moon", "Waning gibbous", "Last quarter", "Waning crescent")

    private fun num(v: Double) = if (v == Math.rint(v)) v.toLong().toString() else v.toString()

    /** The lit part of phase [k] (0..7) of a 100 x 100 moon, as an SVG path ("" for the new moon). */
    fun moonLitPath(k: Int): String {
        if (k == 0) return ""
        if (k == 4) return "M50 10A40 40 0 1 1 50 90A40 40 0 1 1 50 10Z"
        val waxing = k < 4
        val c = cos(Math.PI * k / 4)
        val rx = floor(abs(c) * 4000 + 0.5) / 100
        val rim = if (waxing) 1 else 0
        val bulge = if (waxing == (c > 0)) 0 else 1
        val line = if (rx < 0.5) "L50 10" else "A${num(rx)} 40 0 0 $bulge 50 10"
        return "M50 10A40 40 0 0 $rim 50 90${line}Z"
    }

    // ---- 1. Phase Slide ----

    const val SLIDE_N = 3
    val SLIDE_DONE = listOf(1, 2, 3, 4, 5, 6, 7, 8, 0)
    const val SLIDE_MIN_DISTANCE = 14

    fun slideNeighbours(i: Int): List<Int> {
        val n = SLIDE_N
        val r = i / n
        val c = i % n
        val out = ArrayList<Int>()
        if (r > 0) out.add(i - n)
        if (r < n - 1) out.add(i + n)
        if (c > 0) out.add(i - 1)
        if (c < n - 1) out.add(i + 1)
        return out
    }

    /** Slides tile [i] into the gap, or null when it is not next to it. */
    fun slideMove(s: SlideState, i: Int): SlideState? {
        val blank = s.tiles.indexOf(0)
        if (i !in slideNeighbours(blank)) return null
        val t = s.tiles.toMutableList()
        t[blank] = t[i]; t[i] = 0
        return SlideState(t, s.moves + 1)
    }

    fun slideDistance(s: SlideState): Int {
        var total = 0
        s.tiles.forEachIndexed { i, v ->
            if (v == 0) return@forEachIndexed
            val home = v - 1
            total += abs(i / SLIDE_N - home / SLIDE_N) + abs(i % SLIDE_N - home % SLIDE_N)
        }
        return total
    }

    /** Made by sliding tiles around from the finished picture, so it can always be undone, and kept only if far enough from it. */
    fun slideMake(rnd: () -> Double): SlideState {
        var best: SlideState? = null
        for (tries in 0 until 300) {
            var s = SlideState(SLIDE_DONE, 0)
            var prev = -1
            var k = int(rnd, 70, 110)
            while (k > 0) {
                val blank = s.tiles.indexOf(0)
                val n = pick(rnd, slideNeighbours(blank).filter { it != prev })
                prev = blank
                s = slideMove(s, n)!!
                k--
            }
            s = SlideState(s.tiles, 0)
            if (slideDistance(s) >= SLIDE_MIN_DISTANCE) return s
            if (best == null || slideDistance(s) > slideDistance(best)) best = s
        }
        return best!!
    }

    // ---- 2. Moon Flip ----

    const val FLIP_N = 7
    const val FLIP_MIN_MOVES = 7
    private val flipHome = (1..FLIP_N).toList()

    /** Flips disc [i] and every disc above it; null for the top disc (nothing above it) or a missing one. */
    fun flipApply(s: FlipState, i: Int): FlipState? {
        if (i <= 0 || i >= s.pile.size) return null
        return FlipState(s.pile.subList(0, i + 1).reversed() + s.pile.subList(i + 1, s.pile.size), s.moves + 1)
    }

    /** Fewest flips from every order of the stack (one search from the goal covers all 5,040 orders). */
    private val flipDistances: Map<String, Int> by lazy {
        val dist = HashMap<String, Int>()
        dist[flipHome.joinToString("")] = 0
        var frontier = listOf(flipHome)
        while (frontier.isNotEmpty()) {
            val next = ArrayList<List<Int>>()
            for (pile in frontier) {
                val d = dist[pile.joinToString("")]!!
                for (i in 1 until FLIP_N) {
                    val flipped = pile.subList(0, i + 1).reversed() + pile.subList(i + 1, pile.size)
                    val key = flipped.joinToString("")
                    if (key !in dist) { dist[key] = d + 1; next.add(flipped) }
                }
            }
            frontier = next
        }
        dist
    }

    fun flipMinMoves(s: FlipState): Int = flipDistances[s.pile.joinToString("")]!!

    /** Chosen from the orders that need at least [FLIP_MIN_MOVES] flips even when played perfectly, so there is no lucky shuffle. */
    fun flipMake(rnd: () -> Double): FlipState {
        while (true) {
            val s = FlipState(shuffle(rnd, flipHome), 0)
            if (flipMinMoves(s) >= FLIP_MIN_MOVES) return s
        }
    }
}
