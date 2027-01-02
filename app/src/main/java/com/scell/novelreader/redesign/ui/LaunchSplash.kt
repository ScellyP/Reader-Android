package com.scell.novelreader.redesign.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.scell.novelreader.redesign.data.NightLock
import com.scell.novelreader.redesign.ui.components.CrescentMark
import com.scell.novelreader.redesign.ui.theme.LocalReaderColors
import com.scell.novelreader.redesign.ui.theme.ReaderFonts
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private const val SPLASH_MIN_MS = 1500L
private const val SPLASH_MAX_MS = 60_000L
private const val CYCLE = 3.36f   // one page's whole cycle, seconds
private const val STAGGER = 0.42f // between one page and the next
private val TURN = CubicBezierEasing(.45f, .05f, .25f, 1f)

/**
 * The app's opening screen (#splash in index.html): the crescent, an open book whose pages keep turning, the name
 * and what is happening. It stays at least 1.5 s, until the library is read and the last novel is open, then the
 * book rushes towards you, the screen goes black for a moment, and the page appears.
 */
@Composable
fun LaunchSplash(vm: ReaderViewModel) {
    var gone by remember { mutableStateOf(false) }
    if (gone) return
    val c = LocalReaderColors.current
    var seconds by remember { mutableFloatStateOf(0f) }
    val leave = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { seconds = (it - start) / 1_000_000_000f }
    }
    LaunchedEffect(Unit) {
        delay(SPLASH_MIN_MS)
        // never trap anyone: lift after a minute whatever happens
        withTimeoutOrNull(SPLASH_MAX_MS) {
            snapshotFlow { !vm.hasPermission || (vm.novelsLoaded && vm.openingNovel == null) }.first { it }
        }
        leave.animateTo(1f, tween(620))
        delay(200) // stay black for a moment before the text appears
        gone = true
    }

    Box(
        Modifier.fillMaxSize()
            .background(c.bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        // night sky and the pool of lamplight behind the book
        Canvas(Modifier.fillMaxSize()) {
            NightLock.STAR_SPOTS.forEachIndexed { i, (x, y) ->
                val twinkle = 0.25f + 0.25f * kotlin.math.sin(seconds * 2f + i)
                drawCircle(c.text.copy(alpha = twinkle), (if (i % 5 == 0) 1.4f else 0.8f) * density, Offset(size.width * x / 100f, size.height * y / 100f))
            }
            val r = minOf(size.width, size.height) * 0.39f
            drawCircle(Brush.radialGradient(listOf(Color(0x33E8A83E), Color(0x0FE8A83E), Color.Transparent), center = center, radius = r), r, center)
        }
        CrescentMark(c.text, 58.dp, Modifier.offset(y = (-161).dp))

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            FlippingBook(seconds, Modifier.graphicsLayer {
                val k = 1f + leave.value * leave.value * 23f // the dive into the book
                scaleX = k; scaleY = k
            })
            Spacer(Modifier.height(28.dp))
            Column(Modifier.graphicsLayer { alpha = (1f - leave.value * 3f).coerceIn(0f, 1f) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Novel Reader", color = c.text, fontFamily = ReaderFonts.newsreader, fontSize = 32.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Text("READ BY MOONLIGHT", color = c.faint, fontFamily = ReaderFonts.ui, fontSize = 11.sp, letterSpacing = 3.5.sp)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (vm.novelsLoaded) "Loading your chapters" else "Moonrise over your library",
                        color = c.muted, fontFamily = ReaderFonts.ui, fontSize = 13.sp,
                    )
                    Spacer(Modifier.width(6.dp))
                    for (i in 0..2) {
                        Canvas(Modifier.size(12.dp).graphicsLayer {
                            alpha = 0.25f + 0.75f * maxOf(0f, kotlin.math.sin((seconds - i * 0.15f) / 1.1f * 6.2832f))
                        }) {
                            // a four-pointed sparkle
                            val s = size.width
                            val path = androidx.compose.ui.graphics.Path().apply {
                                moveTo(s * .5f, 0f); lineTo(s * .61f, s * .39f); lineTo(s, s * .5f); lineTo(s * .61f, s * .61f)
                                lineTo(s * .5f, s); lineTo(s * .39f, s * .61f); lineTo(0f, s * .5f); lineTo(s * .39f, s * .39f); close()
                            }
                            drawPath(path, c.accent)
                        }
                    }
                }
            }
        }
        // over the diving book: fades to black, and stays so until the splash is removed
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = ((leave.value - 0.4f) / 0.6f).coerceIn(0f, 1f) }.background(Color.Black))
    }
}

/** A 168 x 120 book, tilted back, with eight pages that turn one after another (.fb-* in index.html). */
@Composable
private fun FlippingBook(seconds: Float, modifier: Modifier) {
    val c = LocalReaderColors.current
    Box(modifier.size(168.dp, 120.dp).graphicsLayer { rotationX = 16f; cameraDistance = 14f * this.density }) {
        // cover and the two resting pages
        Canvas(Modifier.fillMaxSize()) {
            val round = CornerRadius(7.dp.toPx())
            drawRoundRect(Color(0xFF0E1118), cornerRadius = round)
            drawRoundRect(c.accent, cornerRadius = round, style = Stroke(1.5.dp.toPx()))
            val page = Size(78.dp.toPx(), 108.dp.toPx())
            drawRect(Brush.horizontalGradient(listOf(Color(0xFF1B2130), Color(0xFF121620)), 6.dp.toPx(), 84.dp.toPx()), Offset(6.dp.toPx(), 6.dp.toPx()), page)
            drawRect(Brush.horizontalGradient(listOf(Color(0xFF121620), Color(0xFF1B2130)), 84.dp.toPx(), 162.dp.toPx()), Offset(84.dp.toPx(), 6.dp.toPx()), page)
        }
        for (i in 0..7) {
            // page 0 is already part-way through its wait, so something moves at once
            val since = seconds - (i - 2) * STAGGER
            val phase = if (since < 0f) 0f else (since % CYCLE) / CYCLE
            val angle = when {
                phase < 0.25f -> 0f
                phase < 0.5476f -> -180f * TURN.transform((phase - 0.25f) / 0.2976f)
                else -> -180f
            }
            // turning pages on top; on the right the next to turn, on the left the last one turned
            val depth = if (angle > -180f && angle < 0f) 2f else if (angle == 0f) phase else 1f - phase
            Canvas(
                Modifier.zIndex(depth).offset(x = 84.dp, y = 6.dp).size(78.dp, 108.dp).graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    rotationY = angle
                    cameraDistance = 14f * this.density
                },
            ) {
                drawRect(Brush.horizontalGradient(0f to Color(0xFF121620), 0.22f to Color(0xFF1F2535), 1f to Color(0xFF262D40)))
                drawLine(Color(0x33F0EBE1), Offset(size.width - 1f, 0f), Offset(size.width - 1f, size.height), 1.dp.toPx())
                // lines of "text", broken once like two paragraphs
                val top = (if (i % 3 == 0) 18 else 14).dp.toPx()
                val right = size.width - (if (i % 3 == 1) 20 else 12).dp.toPx()
                val bottom = size.height - 14.dp.toPx()
                var y = top
                while (y < bottom) {
                    val at = (y - top) / (bottom - top)
                    if (at < 0.78f || at > 0.84f) drawRect(Color(0x57F0EBE1), Offset(12.dp.toPx(), y), Size(right - 12.dp.toPx(), 2.dp.toPx()))
                    y += 9.dp.toPx()
                }
            }
        }
    }
}
