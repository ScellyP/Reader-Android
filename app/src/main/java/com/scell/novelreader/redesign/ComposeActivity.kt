package com.scell.novelreader.redesign

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.WindowInsetsCompat
import com.scell.novelreader.redesign.ui.NovelReaderApp
import com.scell.novelreader.redesign.ui.ReaderViewModel
import com.scell.novelreader.redesign.ui.theme.PaletteMath
import java.io.File

/**
 * The Jetpack Compose version of the app. It is being built in stages next to the WebView app (MainActivity),
 * with its own launcher icon; both use the same Novel folder and settings.txt. Stage 1: library, reader,
 * side menu, text settings, fetch / delete chapters. See "Compose UI" in Agent.md for what is still to come.
 */
class ComposeActivity : ComponentActivity() {

    private val vm: ReaderViewModel by viewModels()
    private lateinit var insets: WindowInsetsControllerCompat

    private val novelRoot = File("/storage/emulated/0/Novel")

    // "Fetch new chapters" / "Delete chapters": the Termux scripts, exactly as in MainActivity.
    private val chapterTools: ChapterTools = ChapterTools(
        activity = this,
        novelRoot = novelRoot,
        reservedFolder = "Audio",
        requestRunCommandPermission = { termuxPermissionLauncher.launch(ChapterTools.RUN_COMMAND_PERMISSION) },
        onState = { json -> vm.onJobState(json) },
    )

    // Updates from the GitHub release: the same AppUpdater the WebView app uses.
    private val appUpdater: AppUpdater = AppUpdater(activity = this, onState = { json -> vm.onUpdateState(json) })

    // Dims / brightens the screen with the light sensor when "Adaptive brightness" is on.
    private val adaptiveBrightness by lazy { AdaptiveBrightness(this) }

    private val handler = Handler(Looper.getMainLooper())

    private val termuxPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        chapterTools.onPermissionResult(granted)
    }

    private val manageStorageLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.onPermission(hasStoragePermission())
    }

    private val legacyPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.onPermission(hasStoragePermission())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Draw behind the system bars. The status bar (time, battery, signal) and the navigation bar both stay
        // visible and see-through.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        insets = WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            show(WindowInsetsCompat.Type.statusBars())
            show(WindowInsetsCompat.Type.navigationBars())
        }

        val version = readAppVersion()

        appUpdater.start()
        vm.autoUpdate = appUpdater.autoEnabled()
        appUpdater.stateJson().takeIf { it.isNotEmpty() }?.let { vm.onUpdateState(it) }
        handler.postDelayed({ appUpdater.checkOnStart() }, 6000L) // a little after start, not while the reader is opening

        // Follow the "Adaptive brightness" switch (and turn it back off on a phone with no light sensor).
        lifecycleScope.launch {
            snapshotFlow { vm.appearance.adaptiveBrightness }.collect { on ->
                if (on && !adaptiveBrightness.isSupported) vm.updateAppearance { it.copy(adaptiveBrightness = false) }
                else adaptiveBrightness.setEnabled(on)
            }
        }

        // Once the library is read, quietly look for new chapters. Only when Termux is installed and already
        // allowed: a check nobody asked for must never put up a permission prompt.
        lifecycleScope.launch {
            snapshotFlow { vm.novelsLoaded && vm.openingNovel == null }.first { it }
            if (packageManager.getLaunchIntentForPackage("com.termux") != null &&
                ContextCompat.checkSelfPermission(this@ComposeActivity, ChapterTools.RUN_COMMAND_PERMISSION) == PackageManager.PERMISSION_GRANTED
            ) {
                vm.autoCheckNewChapters { name -> chapterTools.fetchNewChapters(name) }
            }
        }

        setContent {
            // Window background and icon colours follow the reading colours (what MainActivity.setThemeColors does).
            val bg = vm.appearance.readBg
            // the night lock and break screens are always dark, whatever the reading colours
            val darkScreen = vm.lock.visible || vm.session.breakDue
            SideEffect {
                val palette = PaletteMath.palette(bg, vm.appearance.readText)
                window.setBackgroundDrawable(ColorDrawable(palette.bg))
                insets.isAppearanceLightNavigationBars = palette.isLight && !darkScreen
                insets.isAppearanceLightStatusBars = palette.isLight && !darkScreen
            }
            NovelReaderApp(
                vm = vm,
                appVersion = version,
                onRequestPermission = ::requestStorageAccess,
                onFetch = {
                    val novel = vm.novel
                    if (novel != null && !vm.joinAutoCheck("fetch")) {
                        val previous = vm.jobStarting("fetch")
                        if (!chapterTools.fetchNewChapters(novel)) vm.jobCouldNotStart(previous)
                    }
                },
                onDeleteChapters = { upTo ->
                    val novel = vm.novel
                    if (novel != null && !vm.joinAutoCheck("delete")) {
                        val previous = vm.jobStarting("delete")
                        if (!chapterTools.deleteChapters(novel, upTo)) vm.jobCouldNotStart(previous)
                    }
                },
                onUpdateAction = { call ->
                    when (call) {
                        "downloadUpdate" -> appUpdater.download()
                        "installUpdate" -> appUpdater.install()
                        else -> appUpdater.check(manual = true)
                    }
                },
                onAutoUpdate = { on -> appUpdater.setAutoEnabled(on); vm.autoUpdate = on },
                onCheckUpdate = { appUpdater.check(manual = true) },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        // Also covers coming back from the "All files access" settings screen.
        vm.lock.resetStar() // reopened while locked: a fresh secret star
        vm.lock.tick()
        vm.session.foreground = true
        appUpdater.onResume()
        adaptiveBrightness.onResume()
        val granted = hasStoragePermission()
        vm.onPermission(granted)
        // Copies the fetch / delete scripts for Termux into the Novel folder (a no-op when they are up to date).
        if (granted) Thread { try { chapterTools.deployScripts() } catch (e: Exception) { /* tried again next time */ } }.start()
    }

    override fun onPause() {
        vm.session.foreground = false // time in other apps is not reading time
        adaptiveBrightness.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        appUpdater.release()
        chapterTools.release()
        super.onDestroy()
    }

    /** Volume keys turn the page while reading, unless that is switched off or a menu is open (then they change the volume). */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val up = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP
        val down = event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        if ((up || down) && vm.hasPermission && vm.appearance.volumeScroll && !vm.menuOpen && !vm.libraryOpen && !vm.lock.visible && !vm.session.breakDue) {
            if (event.action == KeyEvent.ACTION_DOWN) vm.requestScroll(down = down)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    // ---- storage access (same flow as MainActivity) ----

    private fun hasStoragePermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(this, android.Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(this, android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

    private fun requestStorageAccess() {
        if (hasStoragePermission()) { vm.onPermission(true); return }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                manageStorageLauncher.launch(
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply { data = Uri.parse("package:$packageName") }
                )
            } catch (e: Exception) {
                // Some devices lack the app-specific screen; fall back to the general list.
                manageStorageLauncher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            legacyPermissionLauncher.launch(
                arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE, android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
            )
        }
    }

    /** The version shown at the bottom of the side menu comes from assets/version.js: one place to edit it. */
    private fun readAppVersion(): String = try {
        val js = assets.open("version.js").bufferedReader().use { it.readText() }
        Regex("APP_VERSION\\s*=\\s*'([^']+)'").find(js)?.groupValues?.get(1) ?: ""
    } catch (e: Exception) { "" }
}
