package com.scell.novelreader.redesign.data

import kotlin.math.ceil

/**
 * The Moonlit Lock's rules, ported from assets/reader.js (the night window) and assets/moon-lock.js (cheat days,
 * taps, the secret star). Plain Kotlin so it is tested against the page's own functions.
 *
 * Between [START] and [END] (local time) the app covers itself with a lock. On a "cheat day" (a holiday, a Sunday,
 * every other Saturday) tapping the moon enough times cracks the glass and unlocks for an hour. On other days one
 * secret star in the sky opens a puzzle, and solving it unlocks for half an hour.
 */
object NightLock {
    const val START = "00:00"
    const val END = "06:00"

    const val UNLOCK_MS = 60L * 60 * 1000
    const val PUZZLE_UNLOCK_MS = 30L * 60 * 1000
    /** The hidden test run: short, ignores the date, never saves an unlock. */
    const val TEST_TARGET = 20
    const val STAR_HIT = 34f          // dp: how close a tap has to be to the secret star
    const val STAR_HINT_MS = 20_000L  // after this long on the lock the secret star starts to breathe, very faintly

    private val HOLIDAYS = setOf(
        "2026-08-26", "2026-08-29", "2026-09-05", "2026-09-14", "2026-09-19",
        "2026-09-26", "2026-10-02", "2026-10-03", "2026-10-10", "2026-10-17",
        "2026-10-20", "2026-10-21", "2026-10-31", "2026-11-01", "2026-11-07",
        "2026-11-10", "2026-11-21", "2026-11-27", "2026-12-05", "2026-12-19",
        "2026-12-25", "2027-01-26",
    )

    /** Positions (percent of the screen) of the stars in the lock's sky; the secret star is one of them. */
    val STAR_SPOTS: List<Pair<Float, Float>> = listOf(
        33.4f to 16.5f, 9.8f to 53.4f, 8.5f to 50.7f, 43.8f to 8.7f, 42.9f to 81.4f, 24f to 62.2f, 57.2f to 40.1f, 7.4f to 84.4f,
        16.6f to 13.3f, 79.7f to 19.3f, 63.1f to 37.8f, 8.9f to 7.7f, 67f to 43f, 58f to 45.5f, 77.7f to 69.1f, 57f to 52.4f,
        71.6f to 29.6f, 14.1f to 42.1f, 17.3f to 48.9f, 65.8f to 75.4f, 85.3f to 32.1f, 58.9f to 57.7f, 82f to 92.7f, 65.4f to 7.8f,
        63.8f to 97.3f, 29.8f to 39f, 5.1f to 46.3f, 14f to 7.7f, 15.2f to 25.8f, 84.9f to 9.7f, 54.6f to 86.8f, 84.2f to 28.7f,
        36.7f to 86.9f, 17.2f to 18.9f, 24.9f to 48.6f, 27.7f to 2.4f, 37.7f to 56.4f,
    )

    // ---- the night window ----

    fun hhmmToMinutes(hhmm: String): Int {
        val m = Regex("^(\\d{1,2}):(\\d{2})$").find(hhmm) ?: return 0
        return m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
    }

    /**
     * Minutes from [hour]:[minute] until the lock ends, or 0 when it is not night. Handles a window that wraps
     * past midnight (23:00 to 06:00) as well as one that doesn't (00:00 to 06:00).
     */
    fun minutesLeft(hour: Int, minute: Int, start: String = START, end: String = END): Int {
        val s = hhmmToMinutes(start)
        val e = hhmmToMinutes(end)
        val now = hour * 60 + minute
        val inside = if (s < e) now >= s && now < e else now >= s || now < e
        if (!inside) return 0
        return (((e - now) + 1440) % 1440).let { if (it == 0) 1440 else it }
    }

    /** "6:00 AM" for "06:00". */
    fun formatClockTime12(hhmm: String): String {
        val mins = hhmmToMinutes(hhmm)
        val h = mins / 60
        val mm = (mins % 60).toString().padStart(2, '0')
        return "${if (h % 12 == 0) 12 else h % 12}:$mm ${if (h < 12) "AM" else "PM"}"
    }

    /** "Opens again at 6:00 AM (in 5h 12m)". */
    fun opensText(left: Int): String {
        val h = left / 60
        val m = left % 60
        return "Opens again at ${formatClockTime12(END)} (in ${if (h > 0) "${h}h " else ""}${m}m)"
    }

    /** Whether the lock should be showing now. An unlock lets go at once only if the lock was not up yet, or it is ready to be dismissed. */
    fun shouldLock(minutesLeft: Int, unlocked: Boolean, nightLocked: Boolean, dismissReady: Boolean): Boolean =
        minutesLeft > 0 && !(unlocked && (!nightLocked || dismissReady))

    // ---- days ----

    fun localKey(year: Int, month1: Int, day: Int): String = "%04d-%02d-%02d".format(year, month1, day)

    /** [dayOfWeek] is JavaScript's getDay(): 0 = Sunday ... 6 = Saturday. */
    fun isCheatDay(year: Int, month1: Int, day: Int, dayOfWeek: Int): Boolean =
        localKey(year, month1, day) in HOLIDAYS || dayOfWeek == 0 || (dayOfWeek == 6 && ceil(day / 7.0).toInt() % 2 == 1)

    // ---- tapping the moon ----

    /** The 50..100 taps a cheat day asks for, from 32 random bits. */
    fun randomTarget(random32: Long): Int = 50 + ((random32 and 0xFFFFFFFFL) % 51).toInt()

    data class TapState(val count: Int, val target: Int, val progress: Float, val phaseIndex: Int, val done: Boolean)

    fun advanceTap(count: Int, target: Int): TapState {
        val c = if (count < target) count + 1 else count
        val n = minOf(c, target)
        return TapState(n, target, minOf(1f, n.toFloat() / target), n % 8, n >= target)
    }

    // ---- the secret star ----

    /** Is a tap at ([x], [y]) on [star] (percent of the screen) of a screen [width] x [height] at ([left], [top])? */
    fun isStarHit(star: Pair<Float, Float>?, left: Float, top: Float, width: Float, height: Float, x: Float, y: Float, hit: Float = STAR_HIT): Boolean {
        star ?: return false
        val dx = x - (left + width * star.first / 100f)
        val dy = y - (top + height * star.second / 100f)
        return dx * dx + dy * dy <= hit * hit
    }

    /**
     * Picks the secret star, leaving out stars sitting under a button (a tap there would hit the button instead).
     * [avoid] are rectangles as (left, top, right, bottom).
     */
    fun pickSecretStar(
        width: Float, height: Float, avoid: List<FloatArray>, randomIndex: (Int) -> Int, hit: Float = STAR_HIT,
    ): Pair<Float, Float> {
        val free = STAR_SPOTS.filter { st ->
            val px = width * st.first / 100f
            val py = height * st.second / 100f
            avoid.all { r -> px < r[0] - hit || px > r[2] + hit || py < r[1] - hit || py > r[3] + hit }
        }
        val pool = if (free.isNotEmpty()) free else STAR_SPOTS
        return pool[randomIndex(pool.size)]
    }
}
