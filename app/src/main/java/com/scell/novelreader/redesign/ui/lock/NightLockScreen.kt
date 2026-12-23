package com.scell.novelreader.redesign.ui.lock

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scell.novelreader.redesign.data.FlipState
import com.scell.novelreader.redesign.data.GlassGeometry
import com.scell.novelreader.redesign.data.MoonPhase
import com.scell.novelreader.redesign.data.MoonPuzzles
import com.scell.novelreader.redesign.data.NightLock
import com.scell.novelreader.redesign.data.SlideState
import com.scell.novelreader.redesign.ui.theme.ReaderFonts
import kotlinx.coroutines.delay

// The lock is always a night sky, whatever the reading colours are.
private val SKY_TOP = Color(0xFF070914)
private val SKY_BOTTOM = Color(0xFF10142A)
private val MOONLIGHT = Color(0xFFF1E6C8)
private val MOON_DARK = Color(0xFF1C2138)
private val INK = Color(0xFFE8E4D8)
private val DIM = Color(0xFF8D90A6)
private val LINE = Color(0xFF2C3250)

private val SmoothStep = Easing { t -> t * t * (3 - 2 * t) }

/** The full-screen Moonlit Lock. Back does nothing (in the test run it leaves the test). */
@Composable
fun NightLockScreen(lock: LockController) {
    BackHandler { if (lock.test) lock.endTest() }

    val shown = remember { Animatable(0f) }
    val shake = remember { Animatable(0f) }
    val flash = remember { Animatable(0f) }
    var hint by remember { mutableStateOf(false) }

    LaunchedEffect(lock.session) {
        shown.snapTo(0f); shake.snapTo(0f); flash.snapTo(0f)
        hint = false
        delay(NightLock.STAR_HINT_MS)
        hint = true
    }
    LaunchedEffect(lock.glassSerial) {
        if (lock.glassSerial == 0) return@LaunchedEffect
        shown.animateTo(lock.glassTarget, tween(lock.glassMillis, easing = SmoothStep))
        if (lock.done) { delay(250); lock.onShattered() }
    }
    // the screen jolts with every tap, harder as the glass gets worse
    LaunchedEffect(lock.glassSerial) {
        if (lock.glassSerial == 0) return@LaunchedEffect
        val a = GlassGeometry.shakeAmplitude(lock.glassTarget.toDouble()).toFloat()
        val ms = (180 + lock.glassTarget * 100).toInt()
        shake.animateTo(0f, keyframes { durationMillis = ms; 0f at 0; -a at ms / 5; a at ms * 2 / 5; -a * .65f at ms * 3 / 5; a * .35f at ms * 4 / 5 })
    }
    LaunchedEffect(lock.flashSerial) {
        if (lock.flashSerial == 0) return@LaunchedEffect
        flash.animateTo(0f, keyframes { durationMillis = 260; 0f at 0; 0.92f at 47 })
    }
    LaunchedEffect(lock.puzzleSolved) { if (lock.puzzleSolved && lock.test) { delay(1200); lock.endTest() } }

    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(SKY_TOP, SKY_BOTTOM)))) {
        val density = LocalDensity.current
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val hitPx = with(density) { NightLock.STAR_HIT.dp.toPx() }
        val avoid = remember(lock.session) { HashMap<String, FloatArray>() } // screen rectangles of the buttons
        // Choose the secret star once the buttons have been placed.
        LaunchedEffect(lock.session) {
            withFrameNanos { }; withFrameNanos { }
            lock.chooseStar(w, h, avoid.values.toList(), hitPx)
        }

        Box(
            Modifier.fillMaxSize()
                .graphicsLayer { translationX = shake.value * density.density }
                .pointerInput(lock.session) {
                    detectTapGestures { pos ->
                        if (lock.puzzle == null && NightLock.isStarHit(lock.star, 0f, 0f, w, h, pos.x, pos.y, hitPx)) lock.openPuzzle()
                    }
                },
        ) {
            Stars(lock, hint)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Text("MOONLIT LOCK", color = DIM, fontFamily = ReaderFonts.ui, fontSize = 12.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                Text("Time to sleep", color = INK, fontFamily = ReaderFonts.newsreader, fontSize = 32.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Text("Novel Reader is locked for the night.", color = DIM, fontFamily = ReaderFonts.ui, fontSize = 14.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(20.dp))

                if (lock.puzzle == null) {
                    MoonButton(lock, Modifier.onGloballyPositioned { val r = it.boundsInRoot(); avoid["moon"] = floatArrayOf(r.left, r.top, r.right, r.bottom) })
                    Spacer(Modifier.height(20.dp))
                }
                Text(lock.nowText, color = INK, fontFamily = ReaderFonts.newsreader, fontSize = 26.sp)
                Spacer(Modifier.height(4.dp))
                Text(lock.opensText, color = DIM, fontFamily = ReaderFonts.ui, fontSize = 13.sp, textAlign = TextAlign.Center)
                if (lock.puzzle != null) { Spacer(Modifier.height(18.dp)); PuzzlePanel(lock) }
            }
        }

        if (lock.glassActive) {
            val wDp = with(density) { w.toDp().value.toDouble() }
            val hDp = with(density) { h.toDp().value.toDouble() }
            val glass = remember(lock.seed, wDp, hDp) { GlassGeometry.generate(wDp, hDp, lock.seed) }
            GlassOverlay(glass, progress = { shown.value }, modifier = Modifier.fillMaxSize().graphicsLayer { translationX = shake.value * density.density })
        }
        if (flash.value > 0f) Box(Modifier.fillMaxSize().alpha(flash.value).background(Color.White))

        if (lock.test) {
            Box(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp)
                    .onGloballyPositioned { val r = it.boundsInRoot(); avoid["exit"] = floatArrayOf(r.left, r.top, r.right, r.bottom) },
            ) { LockButton("Exit test") { lock.endTest() } }
        }
    }
}

@Composable
private fun Stars(lock: LockController, hint: Boolean) {
    val breathe by rememberInfiniteTransition(label = "stars").animateFloat(
        initialValue = 0.08f, targetValue = 0.5f,
        animationSpec = infiniteRepeatable(tween(1300, easing = CubicBezierEasing(.4f, 0f, .6f, 1f)), RepeatMode.Reverse), label = "breathe",
    )
    Canvas(Modifier.fillMaxSize()) {
        NightLock.STAR_SPOTS.forEachIndexed { i, (x, y) ->
            drawCircle(Color.White.copy(alpha = if (i % 3 == 0) 0.75f else 0.4f), (if (i % 5 == 0) 1.6f else 1f) * density, Offset(size.width * x / 100f, size.height * y / 100f))
        }
        val star = lock.star
        if (star != null && lock.puzzle == null) {
            val at = Offset(size.width * star.first / 100f, size.height * star.second / 100f)
            // Only the test run marks the star with a ring; on the real lock it just starts to breathe after a while.
            if (lock.test) drawCircle(MOONLIGHT.copy(alpha = 0.5f), 14.dp.toPx(), at, style = Stroke(1.dp.toPx()))
            else if (hint) drawCircle(Color.White.copy(alpha = breathe), 3.dp.toPx(), at)
        }
    }
}

/** The moon: the real phase normally, a new phase with every tap while the glass is being broken. */
@Composable
private fun MoonButton(lock: LockController, modifier: Modifier) {
    val tap = lock.tap
    val real = remember(lock.session) { MoonPhase.info(System.currentTimeMillis()) }
    val tapping = lock.glassActive && !lock.done && tap != null && tap.count > 0
    val lit = if (tapping) MoonPhase.phasePath(tap!!.phaseIndex, 60.0, 60.0, 50.0) else MoonPhase.phasePathAt(real.fraction, 60.0, 60.0, 50.0)
    val name = if (tapping) MoonPhase.NAMES[tap!!.phaseIndex] else real.name
    val pop = remember { Animatable(1f) }
    LaunchedEffect(tap?.count) {
        if ((tap?.count ?: 0) > 0) { pop.snapTo(0.88f); pop.animateTo(1f, tween(220, easing = CubicBezierEasing(.2f, .8f, .2f, 1f))) }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier.size(160.dp).clip(CircleShape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { lock.tapMoon() },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(150.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
                val k = size.width / 120f
                scale(k, k, pivot = Offset.Zero) {
                    drawCircle(MOON_DARK, 50f, Offset(60f, 60f))
                    if (lit.isNotEmpty()) drawPath(PathParser().parsePathString(lit).toPath(), MOONLIGHT)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(name, color = DIM, fontFamily = ReaderFonts.ui, fontSize = 13.sp)
    }
}

// ---------------------------------------------------------------------------------------------- puzzles

@Composable
private fun PuzzlePanel(lock: LockController) {
    val state = lock.puzzle ?: return
    val id = lock.puzzleId ?: return
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Color(0xCC0C0F1F)).border(BorderStroke(1.dp, LINE), shape).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(MoonPuzzles.title(id), color = INK, fontFamily = ReaderFonts.newsreader, fontSize = 20.sp, fontWeight = FontWeight.Medium)
        Text(lock.puzzleMessage, color = DIM, fontFamily = ReaderFonts.ui, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 18.sp)
        when (state) {
            is SlideState -> SlideBoard(state) { lock.play(it) }
            is FlipState -> FlipStack(state) { lock.play(it) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(MoonPuzzles.status(state), color = DIM, fontFamily = ReaderFonts.ui, fontSize = 13.sp)
            Spacer(Modifier.width(8.dp))
            LockButton("New puzzle") { lock.newPuzzle() }
            LockButton("Back") { lock.closePuzzle() }
        }
    }
}

@Composable
private fun SmallMoon(phase: Int, size: Dp) {
    val path = remember(phase) { MoonPuzzles.moonLitPath(phase) }
    Canvas(Modifier.size(size)) {
        val k = this.size.width / 100f
        scale(k, k, pivot = Offset.Zero) {
            drawCircle(MOON_DARK, 40f, Offset(50f, 50f))
            drawCircle(LINE, 40f, Offset(50f, 50f), style = Stroke(2f))
            if (path.isNotEmpty()) drawPath(PathParser().parsePathString(path).toPath(), MOONLIGHT)
        }
    }
}

@Composable
private fun SlideBoard(state: SlideState, onMove: (SlideState) -> Unit) {
    // the order to reach, with the gap last
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { for (k in 0 until 8) SmallMoon(k, 22.dp) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (r in 0 until MoonPuzzles.SLIDE_N) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (c in 0 until MoonPuzzles.SLIDE_N) {
                val i = r * MoonPuzzles.SLIDE_N + c
                val v = state.tiles[i]
                val shape = RoundedCornerShape(12.dp)
                Box(
                    Modifier.size(76.dp).clip(shape)
                        .background(if (v == 0) Color.Transparent else Color(0xFF151A30))
                        .border(BorderStroke(1.dp, LINE), shape)
                        .clickable(enabled = v != 0) { MoonPuzzles.slideMove(state, i)?.let(onMove) },
                    contentAlignment = Alignment.Center,
                ) { if (v != 0) SmallMoon(v - 1, 56.dp) }
            }
        }
    }
}

@Composable
private fun FlipStack(state: FlipState, onMove: (FlipState) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        state.pile.forEachIndexed { i, v ->
            val shape = RoundedCornerShape(50)
            Box(
                Modifier.width((60 + v * 30).dp).height(30.dp).clip(shape)
                    .background(MOONLIGHT.copy(alpha = 0.35f + v * 0.09f))
                    .clickable(enabled = i > 0) { MoonPuzzles.flipApply(state, i)?.let(onMove) },
            )
        }
    }
}

@Composable
private fun LockButton(label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.height(40.dp).clip(shape).border(BorderStroke(1.dp, LINE), shape).clickable(onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = INK, fontFamily = ReaderFonts.ui, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
}
