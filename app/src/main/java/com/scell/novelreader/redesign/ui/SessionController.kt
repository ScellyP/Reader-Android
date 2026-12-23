package com.scell.novelreader.redesign.ui

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.scell.novelreader.redesign.data.NightLock
import com.scell.novelreader.redesign.data.SessionState
import com.scell.novelreader.redesign.data.SessionTimer
import java.util.Calendar

/**
 * Keeps the reading timer: saves it (so it survives closing the app), counts down only while the app is in the
 * foreground, and raises [breakDue] when the time is up.
 */
class SessionController(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("novel_reader_compose", Context.MODE_PRIVATE)

    var state by mutableStateOf(
        SessionState(
            mode = prefs.getString("session.mode", "off") ?: "off",
            timeOfDay = prefs.getString("session.time", "") ?: "",
            totalSeconds = prefs.getInt("session.total", 0),
            remainingMs = prefs.getLong("session.remaining", 0L),
            running = false, // after a restart the countdown waits for Resume, like the page
        ),
    )
        private set

    /** The "Time to look at the stars" screen is up. */
    var breakDue by mutableStateOf(false); private set

    /** False while the app is in the background: that time is not reading time. */
    var foreground = false
        set(value) {
            field = value
            lastTick = SystemClock.elapsedRealtime()
            if (!value) save()
        }

    private var lastTick = SystemClock.elapsedRealtime()
    private var lastReminderCheck = System.currentTimeMillis()

    fun change(next: SessionState) {
        state = next
        lastTick = SystemClock.elapsedRealtime()
        save()
    }

    fun dismissBreak() { breakDue = false }

    private fun save() {
        prefs.edit()
            .putString("session.mode", state.mode)
            .putString("session.time", state.timeOfDay)
            .putInt("session.total", state.totalSeconds)
            .putLong("session.remaining", state.remainingMs)
            .apply()
    }

    /** Once a second. [nightLocked]: the daily reminder stays quiet under the night lock. */
    fun tick(nightLocked: Boolean) {
        val now = SystemClock.elapsedRealtime()
        val elapsed = now - lastTick
        lastTick = now
        if (!foreground) return
        if (state.mode == "duration" && state.running) {
            val (next, ranOut) = SessionTimer.tick(state, elapsed)
            state = next
            if (ranOut) { breakDue = true; save() } else if (((next.remainingMs + 500) / 1000) % 15 == 0L) save()
        } else if (state.mode == "time" && state.timeOfDay.isNotEmpty()) {
            val wall = System.currentTimeMillis()
            val minutes = NightLock.hhmmToMinutes(state.timeOfDay)
            val target = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, minutes / 60); set(Calendar.MINUTE, minutes % 60)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            val key = "" + target.get(Calendar.YEAR) + "-" + target.get(Calendar.DAY_OF_YEAR) + "|" + state.timeOfDay
            if (SessionTimer.reminderDue(lastReminderCheck, wall, target.timeInMillis, key, prefs.getString("session.fired", null))) {
                prefs.edit().putString("session.fired", key).apply()
                if (!nightLocked) breakDue = true
            }
            lastReminderCheck = wall
        }
    }
}
