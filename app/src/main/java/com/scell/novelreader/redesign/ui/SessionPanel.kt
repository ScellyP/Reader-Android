package com.scell.novelreader.redesign.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scell.novelreader.redesign.data.NightLock
import com.scell.novelreader.redesign.data.SessionTimer
import com.scell.novelreader.redesign.ui.components.Ico
import com.scell.novelreader.redesign.ui.components.Icon
import com.scell.novelreader.redesign.ui.theme.LocalReaderColors
import com.scell.novelreader.redesign.ui.theme.ReaderFonts
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin

private val PRESETS = listOf(15 to "15m", 30 to "30m", 45 to "45m", 60 to "1h", 90 to "1h 30")

/** The reading-timer panel: a dial shared by "Countdown" (h:m:s) and "Daily time" (a clock time). */
@Composable
fun SessionPanel(vm: ReaderViewModel) {
    val c = LocalReaderColors.current
    val timer = vm.session
    val state = timer.state

    var timeMode by remember { mutableStateOf(state.mode == "time") }
    var unit by remember { mutableStateOf(if (!timeMode && state.totalSeconds >= 3600) "hours" else "minutes") }
    // what the dial shows: the countdown amount, or the clock time being picked
    var dialSeconds by remember(state.totalSeconds) { mutableStateOf(state.totalSeconds) }
    var clockMinutes by remember {
        val now = Calendar.getInstance()
        mutableStateOf(if (state.timeOfDay.isNotEmpty()) NightLock.hhmmToMinutes(state.timeOfDay) else now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE))
    }
    if (timeMode && unit == "seconds") unit = "minutes"

    val (dh, dm, ds) = SessionTimer.hms(dialSeconds)
    val hour24 = clockMinutes / 60
    val minute = clockMinutes % 60
    val pm = hour24 >= 12
    val hhmm = hour24.toString().padStart(2, '0') + ":" + minute.toString().padStart(2, '0')
    val max = if (timeMode && unit == "hours") 12 else if (unit == "hours") 24 else 60
    val value = if (timeMode) (if (unit == "hours") hour24 % 12 else minute) else when (unit) { "hours" -> dh; "minutes" -> dm; else -> ds }
    val counting = !timeMode && (state.running || state.remainingMs > 0)

    fun pick(v: Int) {
        if (timeMode) {
            clockMinutes = if (unit == "hours") (v + if (pm) 12 else 0) * 60 + minute else hour24 * 60 + v
        } else {
            val (h, m, s) = SessionTimer.hms(dialSeconds)
            dialSeconds = when (unit) { "hours" -> v * 3600 + m * 60 + s; "minutes" -> h * 3600 + v * 60 + s; else -> h * 3600 + m * 60 + v }
        }
    }

    Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Ico(Icon.Hourglass, c.accent, 20.dp)
            Text("Reading session", color = c.text, fontFamily = ReaderFonts.newsreader, fontSize = 20.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f).padding(start = 10.dp))
            SquareButton(Icon.Close, onClick = { vm.closePanels() })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Countdown", !timeMode) { timeMode = false }
            Chip("Daily time", timeMode) { timeMode = true }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Segment("Hours", if (timeMode) (if (hour24 % 12 == 0) 12 else hour24 % 12) else dh, unit == "hours") { unit = "hours" }
            Segment("Minutes", if (timeMode) minute else dm, unit == "minutes") { unit = "minutes" }
            if (!timeMode) Segment("Seconds", ds, unit == "seconds") { unit = "seconds" }
        }
        Dial(
            value = value, max = max,
            centre = if (timeMode) NightLock.formatClockTime12(hhmm) else if (counting) SessionTimer.formatClock(state.remainingMs) else value.toString().padStart(2, '0'),
            caption = if (timeMode) unit.replaceFirstChar { it.uppercase() } else if (counting) (if (state.running) "Running" else "Paused") else unit.replaceFirstChar { it.uppercase() },
            onTouch = { if (!timeMode && state.running) timer.change(SessionTimer.pause(state)) },
            onPick = { pick(it) },
            onRelease = { if (!timeMode) timer.change(SessionTimer.commitDial(timer.state, dialSeconds)) },
        )
        if (timeMode) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("AM", !pm) { clockMinutes = (hour24 % 12) * 60 + minute }
                Chip("PM", pm) { clockMinutes = (hour24 % 12 + 12) * 60 + minute }
            }
            Text("Turn the dial to pick a time. You'll be reminded to take a break at that time every day.", color = c.muted, fontFamily = ReaderFonts.ui, fontSize = 12.5.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
            val already = state.mode == "time" && state.timeOfDay == hhmm
            DialogButton((if (already) "Reminder set for " else "Set reminder for ") + NightLock.formatClockTime12(hhmm), primary = true, enabled = !already) {
                timer.change(SessionTimer.setReminder(state, hhmm))
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PRESETS.forEach { (minutes, label) -> Chip(label, dialSeconds == minutes * 60) { timer.change(SessionTimer.preset(state, minutes, dialSeconds)); unit = "minutes" } }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DialogButton(SessionTimer.startLabel(state), primary = true, enabled = dialSeconds > 0 || state.running || state.remainingMs > 0) {
                    timer.change(if (state.running) SessionTimer.pause(state) else SessionTimer.start(state, dialSeconds))
                }
                DialogButton("Reset", primary = false) { timer.change(SessionTimer.reset(state)); dialSeconds = state.totalSeconds }
            }
        }
        Text(SessionTimer.status(state, dialSeconds), color = if (SessionTimer.armed(state)) c.accentStrong else c.faint, fontFamily = ReaderFonts.ui, fontSize = 13.sp, textAlign = TextAlign.Center)
        if (SessionTimer.armed(state)) DialogButton("Turn limit off", primary = false) { timer.change(SessionTimer.off()); dialSeconds = 0 }
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = LocalReaderColors.current
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.height(34.dp).clip(shape).background(if (selected) c.accentSoft else Color.Transparent)
            .border(BorderStroke(1.dp, if (selected) c.accentLine else c.border), shape).clickable(onClick = onClick).padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (selected) c.accentStrong else c.muted, fontFamily = ReaderFonts.ui, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun Segment(label: String, value: Int, active: Boolean, onClick: () -> Unit) {
    val c = LocalReaderColors.current
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.clip(shape).background(if (active) c.accentSoft else Color.Transparent).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, color = c.faint, fontFamily = ReaderFonts.ui, fontSize = 11.sp)
        Text(value.toString().padStart(2, '0'), color = if (active) c.accentStrong else c.text, fontFamily = ReaderFonts.newsreader, fontSize = 24.sp)
    }
}

/** The round dial (radius 88 on a 220 grid): ticks, the arc up to the value, and a handle you drag around. */
@Composable
private fun Dial(value: Int, max: Int, centre: String, caption: String, onTouch: () -> Unit, onPick: (Int) -> Unit, onRelease: () -> Unit) {
    val c = LocalReaderColors.current
    val haptic = LocalHapticFeedback.current
    // the gesture block below is created once per dial size, so it reads the newest callbacks through these
    val latestValue = rememberUpdatedState(value)
    val touch = rememberUpdatedState(onTouch)
    val picked = rememberUpdatedState(onPick)
    val release = rememberUpdatedState(onRelease)
    Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(max) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var last = latestValue.value
                    fun at(p: Offset) {
                        val v = SessionTimer.pointerToValue(p.x - size.width / 2f, p.y - size.height / 2f, max)
                        if (v != last) { last = v; picked.value(v); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                    }
                    touch.value()
                    down.consume()
                    at(down.position)
                    do {
                        val event = awaitPointerEvent()
                        val ch = event.changes.firstOrNull { it.id == down.id }
                        if (ch != null && ch.pressed) { at(ch.position); ch.consume() }
                    } while (event.changes.any { it.pressed })
                    release.value()
                }
            },
        ) {
            val k = size.width / 220f
            val centreAt = Offset(110f * k, 110f * k)
            val radius = 88f * k
            fun on(r: Float, angle: Double) = Offset(centreAt.x + (cos(angle) * r).toFloat(), centreAt.y + (sin(angle) * r).toFloat())
            drawCircle(c.border, radius, centreAt, style = Stroke(10f * k))
            val major = if (max == 24) 6 else if (max == 12) 3 else 5
            for (i in 0 until max) {
                val a = i.toDouble() / max * Math.PI * 2 - Math.PI / 2
                val big = i % major == 0
                val outer = 75f * k
                drawLine(if (big) c.muted else c.faint, on(outer - (if (big) 9f else 5f) * k, a), on(outer, a), strokeWidth = (if (big) 2f else 1f) * k)
            }
            val fraction = value.toFloat() / max
            drawArc(c.accent, startAngle = -90f, sweepAngle = 360f * fraction, useCenter = false, topLeft = Offset(centreAt.x - radius, centreAt.y - radius), size = Size(radius * 2, radius * 2), style = Stroke(10f * k, cap = StrokeCap.Round))
            val handle = on(radius, fraction * Math.PI * 2 - Math.PI / 2)
            drawCircle(c.accentStrong, 11f * k, handle)
            drawCircle(c.bg, 4f * k, handle)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(centre, color = c.text, fontFamily = ReaderFonts.newsreader, fontSize = 30.sp)
            Text(caption, color = c.faint, fontFamily = ReaderFonts.ui, fontSize = 12.sp)
        }
    }
}

/** "Time to look at the stars": shown when the limit is reached, until dismissed. */
@Composable
fun BreakOverlay(onDismiss: () -> Unit) {
    BackHandler { onDismiss() }
    Box(
        Modifier.fillMaxSize().background(Color(0xFF070914))
            // swallow every touch so nothing underneath reacts
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            NightLock.STAR_SPOTS.forEachIndexed { i, (x, y) ->
                drawCircle(Color.White.copy(alpha = if (i % 3 == 0) 0.75f else 0.4f), (if (i % 5 == 0) 1.6f else 1f) * density, Offset(size.width * x / 100f, size.height * y / 100f))
            }
        }
        Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Time to look at the stars", color = Color(0xFFE8E4D8), fontFamily = ReaderFonts.newsreader, fontSize = 28.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Text("You've reached the reading limit you set. Rest your eyes for a bit; the sky is bigger than the page.", color = Color(0xFF8D90A6), fontFamily = ReaderFonts.ui, fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            DialogButton("Keep reading", primary = true, onClick = onDismiss)
        }
    }
}
