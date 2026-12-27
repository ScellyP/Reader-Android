package com.scell.novelreader.redesign.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.scell.novelreader.redesign.R
import com.scell.novelreader.redesign.data.Appearance

/** The page's CSS variables (--bg, --panel-2, --accent-soft ...) as Compose colours. */
class ReaderColors(p: UiPalette) {
    val bg = Color(p.bg)
    val panel = Color(p.panel)
    val panel2 = Color(p.panel2)
    val raised = Color(p.raised)
    val border = Color(p.border)
    val borderStrong = Color(p.borderStrong)
    val text = Color(p.text)
    val muted = Color(p.muted)
    val faint = Color(p.faint)
    val accent = Color(p.accent)
    val accentStrong = Color(p.accentStrong)
    val accentInk = Color(p.accentInk)
    val accentSoft = Color(p.accentSoft)
    val accentLine = Color(p.accentLine)
    val overlay = Color(p.overlay)
    val danger = Color(0xFFE77A6A)
    val scrim = Color(0x8C000000)
    val isLight = p.isLight
}

val LocalReaderColors = staticCompositionLocalOf { ReaderColors(PaletteMath.palette("#0b0d12", "#cfc9bb")) }

/** The page's two fonts: --font-ui (Manrope) and --font-book (Newsreader), plus the reader's font choices. */
object ReaderFonts {
    // One file per weight: a variable font drawn without settings uses its default, which for Manrope is ExtraLight.
    val ui: FontFamily by lazy {
        FontFamily(
            Font(R.font.manrope_400, FontWeight(400)),
            Font(R.font.manrope_500, FontWeight(500)),
            Font(R.font.manrope_600, FontWeight(600)),
            Font(R.font.manrope_700, FontWeight(700)),
            Font(R.font.manrope_800, FontWeight(800)),
        )
    }
    val newsreader: FontFamily by lazy {
        FontFamily(
            Font(R.font.newsreader_400, FontWeight(400)),
            Font(R.font.newsreader_500, FontWeight(500)),
            Font(R.font.newsreader_600, FontWeight(600)),
            Font(R.font.newsreader_700, FontWeight(700)),
        )
    }
    private val lora: FontFamily by lazy {
        FontFamily(
            Font(R.font.lora_400, FontWeight(400)),
            Font(R.font.lora_500, FontWeight(500)),
            Font(R.font.lora_600, FontWeight(600)),
            Font(R.font.lora_700, FontWeight(700)),
        )
    }
    private val atkinson: FontFamily by lazy {
        FontFamily(Font(R.font.atkinson_regular, FontWeight.Normal), Font(R.font.atkinson_bold, FontWeight.Bold))
    }

    /** The choices of the font drop-down: label and the CSS value that is stored in settings.txt. */
    val choices = listOf(
        "Newsreader" to "'Newsreader', Georgia, serif",
        "Lora" to "'Lora', Georgia, serif",
        "Atkinson" to "'Atkinson Hyperlegible', Arial, sans-serif",
        "Manrope" to "'Manrope', system-ui, sans-serif",
        "Georgia" to "Georgia, 'Times New Roman', serif",
    )

    fun labelFor(css: String): String = choices.firstOrNull { it.second == css }?.first
        ?: choices.firstOrNull { css.contains(it.first, ignoreCase = true) }?.first ?: "Newsreader"

    /** A stored CSS font-family string -> the font to draw with. */
    fun forCss(css: String): FontFamily = when {
        css.contains("Newsreader", ignoreCase = true) -> newsreader
        css.contains("Lora", ignoreCase = true) -> lora
        css.contains("Atkinson", ignoreCase = true) -> atkinson
        css.contains("Manrope", ignoreCase = true) -> ui
        css.contains("Georgia", ignoreCase = true) -> FontFamily.Serif
        else -> newsreader
    }
}

/** Colours come from the reading colours (page + text), like applyUiTheme() in reader.js. */
@Composable
fun ReaderTheme(appearance: Appearance, content: @Composable () -> Unit) {
    val colors = remember(appearance.readBg, appearance.readText) {
        ReaderColors(PaletteMath.palette(appearance.readBg, appearance.readText))
    }
    val scheme = if (colors.isLight) {
        lightColorScheme(primary = colors.accent, onPrimary = colors.accentInk, background = colors.bg, surface = colors.panel, onSurface = colors.text, onBackground = colors.text)
    } else {
        darkColorScheme(primary = colors.accent, onPrimary = colors.accentInk, background = colors.bg, surface = colors.panel, onSurface = colors.text, onBackground = colors.text)
    }
    CompositionLocalProvider(LocalReaderColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
