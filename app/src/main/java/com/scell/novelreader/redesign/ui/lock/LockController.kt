package com.scell.novelreader.redesign.ui.lock

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.scell.novelreader.redesign.MoonUnlockStore
import com.scell.novelreader.redesign.data.MoonPuzzles
import com.scell.novelreader.redesign.data.NightLock
import com.scell.novelreader.redesign.data.PuzzleState
import java.security.SecureRandom
import java.util.Calendar

/**
 * The state of the Moonlit Lock (updateNightLock in reader.js and the session part of moon-lock.js). The rules are
 * in data/NightLock.kt; unlocks are saved by the same MoonUnlockStore the WebView app uses (timed from the phone's
 * boot clock and signed), so an unlock earned in one version counts in the other and changing the date does nothing.
 */
class LockController(context: Context) {
    private val store = MoonUnlockStore(context)
    private val random = SecureRandom()

    var visible by mutableStateOf(false); private set
    var test by mutableStateOf(false); private set
    var nowText by mutableStateOf(""); private set
    var opensText by mutableStateOf(""); private set

    /** Bumped for every new lock session, so the screen starts its animations and star afresh. */
    var session by mutableIntStateOf(0); private set
    var tap by mutableStateOf<NightLock.TapState?>(null); private set
    /** True on a cheat day (and in the test, and once a puzzle is solved): the glass is in play. */
    var glassActive by mutableStateOf(false); private set
    var done by mutableStateOf(false); private set
    var seed by mutableIntStateOf(1); private set

    // the glass animates towards [glassTarget] over [glassMillis] each time [glassSerial] changes
    var glassTarget by mutableFloatStateOf(0f); private set
    var glassMillis by mutableIntStateOf(350); private set
    var glassSerial by mutableIntStateOf(0); private set
    var flashSerial by mutableIntStateOf(0); private set

    var puzzleAvailable by mutableStateOf(false); private set
    var puzzleId by mutableStateOf<String?>(null); private set
    var puzzle by mutableStateOf<PuzzleState?>(null); private set
    var puzzleMessage by mutableStateOf(""); private set
    var puzzleSolved by mutableStateOf(false); private set
    /** The secret star, as percent of the screen. Chosen once the screen knows its size. */
    var star by mutableStateOf<Pair<Float, Float>?>(null); private set

    private var unlockReady = false

    private fun rnd() = random.nextDouble()

    // ---- the clock ----

    /** Call once a second (and when the app comes back). */
    fun tick() {
        if (test) return
        val now = Calendar.getInstance()
        val hour = now.get(Calendar.HOUR_OF_DAY)
        val minute = now.get(Calendar.MINUTE)
        val left = NightLock.minutesLeft(hour, minute)
        if (left == 0 && !visible) return // daytime: don't even touch the keystore
        val unlocked = store.remainingMs() > 0
        val lockNow = NightLock.shouldLock(left, unlocked, visible, unlockReady)
        if (lockNow && !visible) {
            visible = true
            startSession()
        } else if (!lockNow && visible) {
            stop()
        }
        if (visible) {
            nowText = NightLock.formatClockTime12("$hour:" + minute.toString().padStart(2, '0'))
            opensText = NightLock.opensText(left)
        }
    }

    /** The app was reopened while still locked: a fresh secret star, and any half-played puzzle is put away. */
    fun resetStar() {
        if (!visible || test || !puzzleAvailable || puzzleSolved) return
        closePuzzle()
        session++
        star = null
    }

    // ---- sessions ----

    private fun startSession() {
        val today = Calendar.getInstance()
        val cheat = NightLock.isCheatDay(
            today.get(Calendar.YEAR), today.get(Calendar.MONTH) + 1, today.get(Calendar.DAY_OF_MONTH),
            today.get(Calendar.DAY_OF_WEEK) - 1,
        )
        val active = test || cheat
        val target = if (test) NightLock.TEST_TARGET else NightLock.randomTarget(random.nextInt().toLong())
        tap = if (active) NightLock.TapState(0, target, 0f, 0, false) else null
        glassActive = active
        done = false
        unlockReady = false
        glassTarget = 0f
        glassSerial = 0
        flashSerial = 0
        seed = random.nextInt(Int.MAX_VALUE)
        puzzleAvailable = test || !cheat
        puzzleSolved = false
        closePuzzle()
        star = null
        session++
    }

    private fun stop() {
        visible = false
        tap = null
        glassActive = false
        done = false
        puzzleAvailable = false
        puzzleSolved = false
        closePuzzle()
        star = null
        unlockReady = false
    }

    /** The hidden test run (the faint moon at the bottom of the Reading panel). Never saves an unlock. */
    fun startTest() {
        if (visible && !test) return
        test = true
        visible = true
        nowText = "Test mode"
        opensText = "Tap the moon, or the ringed star for a puzzle"
        startSession()
    }

    fun endTest() {
        if (!test) return
        test = false
        stop()
        tick()
    }

    // ---- tapping the moon (cheat days) ----

    fun tapMoon() {
        val t = tap ?: return
        if (!glassActive || done) return
        val next = NightLock.advanceTap(t.count, t.target)
        tap = next
        done = next.done
        if (next.done && !test) store.grant(NightLock.UNLOCK_MS)
        glassTarget = next.progress
        glassMillis = if (next.done) 900 else 350
        glassSerial++
        if (next.done) flashSerial++
    }

    /** The glass has finished shattering: open the reader (or start over if the unlock could not be saved). */
    fun onShattered() {
        if (!done) return
        if (test) { endTest(); return }
        if (store.remainingMs() > 0) { unlockReady = true; tick() } else startSession()
    }

    // ---- the secret star and the puzzles (other days) ----

    fun chooseStar(width: Float, height: Float, avoid: List<FloatArray>, hitPx: Float) {
        if (!puzzleAvailable || star != null) return
        star = NightLock.pickSecretStar(width, height, avoid, { n -> random.nextInt(n) }, hitPx)
    }

    fun openPuzzle() {
        if (!puzzleAvailable) return
        puzzleId = null
        newPuzzle()
    }

    /** A fresh random puzzle, never the same type twice in a row. */
    fun newPuzzle() {
        if (puzzleSolved) return
        val id = MoonPuzzles.pickType(::rnd, puzzleId)
        puzzleId = id
        puzzle = MoonPuzzles.make(id, ::rnd)
        puzzleMessage = MoonPuzzles.rule(id)
    }

    fun closePuzzle() {
        puzzle = null
        puzzleId = null
    }

    fun play(next: PuzzleState) {
        if (puzzleSolved) return
        puzzle = next
        if (!MoonPuzzles.solved(next)) return
        puzzleSolved = true
        if (test) {
            puzzleMessage = "Solved! (test: nothing saved)"
            return
        }
        store.grant(NightLock.PUZZLE_UNLOCK_MS)
        if (store.remainingMs() <= 0) { // couldn't be saved: stay locked, let them retry
            puzzleSolved = false
            puzzleMessage = "Solved, but the unlock could not be saved. Try a new puzzle."
            return
        }
        puzzleMessage = "Unlocked for 30 minutes."
        // the screen cracks and shatters over the solved puzzle, then opens the reader
        glassActive = true
        done = true
        glassTarget = 1f
        glassMillis = 1600
        glassSerial++
        flashSerial++
    }
}
