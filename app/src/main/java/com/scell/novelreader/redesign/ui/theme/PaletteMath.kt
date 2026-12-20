package com.scell.novelreader.redesign.ui.theme

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The page colour and text colour drive the whole UI (see applyUiTheme in assets/reader.js): every
 * surface, border and muted tone is a mix of the two. Colours are plain 0xAARRGGBB Ints here so this
 * runs (and is tested) without Android or Compose; ReaderTheme.kt turns them into Compose Colors.
 */
data class UiPalette(
    val bg: Int, val panel: Int, val panel2: Int, val raised: Int,
    val border: Int, val borderStrong: Int,
    val text: Int, val muted: Int, val faint: Int,
    val accent: Int, val accentStrong: Int, val accentInk: Int,
    val accentSoft: Int, val accentLine: Int,
    val overlay: Int, val overlaySoft: Int,
    val isLight: Boolean,
)

object PaletteMath {

    /** "#rgb", "#rrggbb" or "#rrggbbaa" (CSS order) -> opaque 0xFFRRGGBB; anything else -> black, like hexToRgb. */
    fun parseHex(hex: String): Int {
        var h = hex.trim().removePrefix("#")
        if (h.length == 3) h = h.map { "$it$it" }.joinToString("")
        if (h.length == 8) h = h.substring(0, 6)
        val n = if (h.length == 6) h.toIntOrNull(16) else null
        return 0xFF000000.toInt() or (n ?: 0)
    }

    fun toHex(argb: Int): String = "#%02x%02x%02x".format((argb shr 16) and 255, (argb shr 8) and 255, argb and 255)

    private fun ch(c: Int, shift: Int) = (c shr shift) and 255

    private fun rgb(r: Double, g: Double, b: Double): Int {
        fun clamp(v: Double) = v.roundToInt().coerceIn(0, 255)
        return (0xFF shl 24) or (clamp(r) shl 16) or (clamp(g) shl 8) or clamp(b)
    }

    /** Moves colour a the fraction t of the way towards colour b. */
    fun mix(a: Int, b: Int, t: Double): Int = rgb(
        ch(a, 16) + (ch(b, 16) - ch(a, 16)) * t,
        ch(a, 8) + (ch(b, 8) - ch(a, 8)) * t,
        ch(a, 0) + (ch(b, 0) - ch(a, 0)) * t,
    )

    fun withAlpha(c: Int, alpha: Double): Int = ((alpha * 255).roundToInt().coerceIn(0, 255) shl 24) or (c and 0xFFFFFF)

    fun luminance(c: Int): Double {
        fun lin(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * lin(ch(c, 16)) + 0.7152 * lin(ch(c, 8)) + 0.0722 * lin(ch(c, 0))
    }

    fun palette(bgHex: String, textHex: String): UiPalette {
        val bg = parseHex(bgHex)
        val text = parseHex(textHex)
        val light = luminance(bg) > 0.4
        return UiPalette(
            bg = bg, panel = bg,
            panel2 = mix(bg, text, 0.07), raised = mix(bg, text, 0.12),
            border = mix(bg, text, 0.17), borderStrong = mix(bg, text, 0.27),
            text = text, muted = mix(text, bg, 0.28), faint = mix(text, bg, 0.48),
            accent = text, accentStrong = mix(text, if (light) 0xFF000000.toInt() else 0xFFFFFFFF.toInt(), 0.15),
            accentInk = bg, accentSoft = withAlpha(text, 0.13), accentLine = withAlpha(text, 0.42),
            overlay = withAlpha(bg, 0.93), overlaySoft = withAlpha(bg, 0.5),
            isLight = light,
        )
    }
}
