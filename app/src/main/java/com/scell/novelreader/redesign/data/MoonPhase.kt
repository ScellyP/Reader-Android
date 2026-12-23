package com.scell.novelreader.redesign.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** The real phase of the moon (assets/moon-lock.js): low-precision sun and moon longitudes, good to about a degree. */
data class MoonPhaseInfo(val fraction: Double, val illumination: Double, val index: Int, val name: String, val waxing: Boolean)

object MoonPhase {
    val NAMES = listOf("New Moon", "Waxing Crescent", "First Quarter", "Waxing Gibbous", "Full Moon", "Waning Gibbous", "Last Quarter", "Waning Crescent")

    private const val J2000_UTC_NOON_MS = 946728000000L // Date.UTC(2000, 0, 1, 12)

    private fun wrap(x: Double) = ((x % 360) + 360) % 360

    fun info(epochMs: Long): MoonPhaseInfo {
        val d = (epochMs - J2000_UTC_NOON_MS) / 86400000.0
        val rad = PI / 180
        val moonLon = 218.316 + 13.176396 * d + 6.289 * sin(rad * wrap(134.963 + 13.064993 * d))
        val g = rad * wrap(357.528 + 0.9856003 * d)
        val sunLon = 280.460 + 0.9856474 * d + 1.915 * sin(g) + 0.020 * sin(2 * g)
        val elongation = wrap(moonLon - sunLon) // 0 new, 90 first quarter, 180 full, 270 last quarter
        val fraction = elongation / 360
        val illumination = (1 - cos(rad * elongation)) / 2
        val index = floor(fraction * 8 + 0.5).toInt() % 8
        return MoonPhaseInfo(fraction, illumination, index, NAMES[index], fraction < .5)
    }

    /** A number the way JavaScript prints it in a template string: 50, not 50.0. */
    private fun n(v: Double): String = if (v == Math.rint(v) && abs(v) < 1e15) v.toLong().toString() else v.toString()

    private fun disc(cx: Double, cy: Double, r: Double) =
        "M ${n(cx - r)} ${n(cy)} A ${n(r)} ${n(r)} 0 1 1 ${n(cx + r)} ${n(cy)} A ${n(r)} ${n(r)} 0 1 1 ${n(cx - r)} ${n(cy)} Z"

    /** The lit part for one of the 8 named phases, as an SVG path ("" for the new moon). */
    fun phasePath(index: Int, cx: Double, cy: Double, r: Double): String {
        val k = ((index % 8) + 8) % 8
        if (k == 0) return ""
        if (k == 4) return disc(cx, cy, r)
        val waxing = k < 4
        val top = "${n(cx)} ${n(cy - r)}"
        val bottom = "${n(cx)} ${n(cy + r)}"
        val limbSweep = if (waxing) 1 else 0
        val rx = r * abs(cos(k * PI / 4))
        val quarter = k == 2 || k == 6
        val termSweep = if (k == 3 || k == 7) 1 else 0
        val term = if (quarter) "L $top" else "A ${n(rx)} ${n(r)} 0 0 $termSweep $top"
        return "M $top A ${n(r)} ${n(r)} 0 0 $limbSweep $bottom $term Z"
    }

    /** The lit part for any point in the cycle (0..1), not just the 8 steps. */
    fun phasePathAt(fraction: Double, cx: Double, cy: Double, r: Double): String {
        val theta = 2 * PI * fraction
        val c = cos(theta)
        val illum = (1 - c) / 2
        if (illum < .015) return ""
        if (illum > .985) return disc(cx, cy, r)
        val waxing = fraction < .5
        val top = "${n(cx)} ${n(cy - r)}"
        val bottom = "${n(cx)} ${n(cy + r)}"
        val limbSweep = if (waxing) 1 else 0
        val rx = r * abs(c)
        val termSweep = if (waxing) (if (c > 0) 0 else 1) else (if (c > 0) 1 else 0)
        val term = if (rx < .5) "L $top" else "A ${n(rx)} ${n(r)} 0 0 $termSweep $top"
        return "M $top A ${n(r)} ${n(r)} 0 0 $limbSweep $bottom $term Z"
    }
}
