package com.scell.novelreader.redesign.data

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor

/**
 * The reading-session timer ("Reading session limit" in assets/reader.js). Two modes that exclude each other:
 * "duration", a countdown that only runs while the app is in the foreground, and "time", one break reminder a day
 * at a clock time. Plain Kotlin; SessionController keeps and saves the state.
 */
data class SessionState(
    val mode: String = "off",          // "off" | "duration" | "time"
    val timeOfDay: String = "",        // "HH:MM", 24h
    val totalSeconds: Int = 0,         // what was dialled in
    val remainingMs: Long = 0,
    val running: Boolean = false,
)

object SessionTimer {
    private fun pad2(n: Int) = n.toString().padStart(2, '0')

    /** "1:02:03" or "2:03", rounding up to whole seconds. */
    fun formatClock(ms: Long): String {
        val total = maxOf(0.0, ceil(ms / 1000.0)).toLong()
        val h = total / 3600
        val m = ((total % 3600) / 60).toInt()
        val s = (total % 60).toInt()
        return if (h > 0) "$h:${pad2(m)}:${pad2(s)}" else "$m:${pad2(s)}"
    }

    /** hours, minutes, seconds of a number of seconds (hours wrap at 24). */
    fun hms(totalSeconds: Int): Triple<Int, Int, Int> {
        val s = maxOf(0, totalSeconds)
        return Triple((s / 3600) % 24, (s / 60) % 60, s % 60)
    }

    fun armed(s: SessionState): Boolean =
        (s.mode == "duration" && (s.running || s.remainingMs > 0)) || (s.mode == "time" && s.timeOfDay.isNotEmpty())

    fun startLabel(s: SessionState) = if (s.running) "Pause" else if (s.remainingMs > 0) "Resume" else "Start"

    /** The line under the dial. [dialSeconds] is what the dial currently shows. */
    fun status(s: SessionState, dialSeconds: Int): String = when {
        s.mode == "time" && s.timeOfDay.isNotEmpty() -> "Break reminder at ${NightLock.formatClockTime12(s.timeOfDay)} daily"
        s.mode == "duration" && (s.running || s.remainingMs > 0) -> (if (s.running) "Break in " else "Paused at ") + formatClock(s.remainingMs)
        s.mode == "duration" && dialSeconds > 0 -> "Ready \u2014 press Start for " + formatClock(dialSeconds * 1000L)
        else -> "No limit set"
    }

    // ---- changes ----

    /** Start or resume; does nothing when nothing is dialled in. */
    fun start(s: SessionState, dialSeconds: Int): SessionState {
        var remaining = s.remainingMs
        var total = s.totalSeconds
        if (remaining <= 0) {
            if (dialSeconds <= 0) return s
            remaining = dialSeconds * 1000L
            total = dialSeconds
        }
        return s.copy(mode = "duration", totalSeconds = total, remainingMs = remaining, running = true)
    }

    fun pause(s: SessionState) = s.copy(running = false)
    fun reset(s: SessionState) = s.copy(running = false, remainingMs = 0)

    /** The dial was let go on [seconds]. Zero switches a countdown off. */
    fun commitDial(s: SessionState, seconds: Int): SessionState {
        val mode = if (seconds > 0) "duration" else if (s.mode == "duration") "off" else s.mode
        return s.copy(mode = mode, totalSeconds = seconds, remainingMs = 0, running = false)
    }

    /** A preset chip; tapping the one already dialled in clears it. */
    fun preset(s: SessionState, minutes: Int, dialSeconds: Int): SessionState =
        commitDial(s, if (dialSeconds == minutes * 60) 0 else minutes * 60)

    fun setReminder(s: SessionState, hhmm: String) = s.copy(mode = "time", timeOfDay = hhmm, running = false, remainingMs = 0)

    fun off() = SessionState()

    /** One tick of the countdown after [elapsedMs] in the foreground; the second value is true when the time just ran out. */
    fun tick(s: SessionState, elapsedMs: Long): Pair<SessionState, Boolean> {
        if (s.mode != "duration" || !s.running) return s to false
        val left = s.remainingMs - elapsedMs
        return if (left <= 0) s.copy(remainingMs = 0, running = false) to true else s.copy(remainingMs = left) to false
    }

    /** Does the daily reminder go off now? Once per day and time, when the clock passes [targetMs] between two checks. */
    fun reminderDue(lastCheckMs: Long, nowMs: Long, targetMs: Long, firedKey: String, storedKey: String?): Boolean =
        lastCheckMs < targetMs && nowMs >= targetMs && storedKey != firedKey

    /** Where a finger at ([dx], [dy]) from the dial's centre points, in steps of a dial with [max] positions (0 at 12 o'clock). */
    fun pointerToValue(dx: Float, dy: Float, max: Int): Int {
        var angle = atan2(dy.toDouble(), dx.toDouble()) + PI / 2
        if (angle < 0) angle += PI * 2
        val v = floor(angle / (PI * 2) * max + 0.5).toInt()
        return if (v >= max) 0 else v
    }
}
