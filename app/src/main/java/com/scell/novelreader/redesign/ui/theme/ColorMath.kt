package com.scell.novelreader.redesign.ui.theme

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Hue 0..360, saturation and value 0..1: the model behind the colour wheel (assets/color-wheel.js). */
data class Hsv(val h: Double, val s: Double, val v: Double)

object ColorMath {
    /** 0xFFRRGGBB */
    fun hsvToRgb(h: Double, s: Double, v: Double): Int {
        val c = v * s
        val x = c * (1 - abs((h / 60) % 2 - 1))
        val m = v - c
        var r = 0.0; var g = 0.0; var b = 0.0
        when {
            h < 60 -> { r = c; g = x }
            h < 120 -> { r = x; g = c }
            h < 180 -> { g = c; b = x }
            h < 240 -> { g = x; b = c }
            h < 300 -> { r = x; b = c }
            else -> { r = c; b = x }
        }
        fun ch(d: Double) = jsRound((d + m) * 255)
        return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }

    fun rgbToHsv(rgb: Int): Hsv {
        val r = ((rgb shr 16) and 255) / 255.0
        val g = ((rgb shr 8) and 255) / 255.0
        val b = (rgb and 255) / 255.0
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val d = mx - mn
        var h = 0.0
        if (d != 0.0) {
            h = when (mx) {
                r -> 60 * (((g - b) / d) % 6)
                g -> 60 * ((b - r) / d + 2)
                else -> 60 * ((r - g) / d + 4)
            }
        }
        return Hsv((h + 360) % 360, if (mx != 0.0) d / mx else 0.0, mx)
    }

    /** "#rrggbb" of an opaque colour. */
    fun toHex(rgb: Int): String = "#%02x%02x%02x".format((rgb shr 16) and 255, (rgb shr 8) and 255, rgb and 255)

    /** Strict "#rrggbb" (the # is optional); null for anything else, like the wheel's hex box. */
    fun parseHex6(text: String): Int? {
        val m = Regex("^#?([0-9a-fA-F]{6})$").find(text.trim()) ?: return null
        return 0xFF000000.toInt() or m.groupValues[1].toInt(16)
    }

    /** Where a touch at ([x], [y]) relative to the wheel's centre (radius [radius]) lands: hue from the angle, saturation from the distance. */
    fun wheelPoint(x: Float, y: Float, radius: Float, current: Hsv): Hsv {
        val h = (Math.toDegrees(atan2(y.toDouble(), x.toDouble())) + 360) % 360
        val s = (hypot(x.toDouble(), y.toDouble()) / radius).coerceIn(0.0, 1.0)
        return current.copy(h = h, s = s)
    }

    /** JavaScript's Math.round: halves go up (Kotlin's roundToInt rounds half away from zero for negatives; values here are >= 0). */
    private fun jsRound(d: Double): Int = Math.floor(d + 0.5).toInt().coerceIn(0, 255)
}
