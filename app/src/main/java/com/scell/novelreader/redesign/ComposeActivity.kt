package com.scell.novelreader.redesign

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.SideEffect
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

        // Draw behind the system bars. The status bar stays hidden (the reader draws its own clock) and the
        // navigation bar stays visible but see-through, like the WebView app.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        insets = WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.statusBars())
            show(WindowInsetsCompat.Type.navigationBars())
        }

        val version = readAppVersion()
        setContent {
            // Window background and icon colours follow the reading colours (what MainActivity.setThemeColors does).
            val bg = vm.appearance.readBg
            SideEffect {
                val palette = PaletteMath.palette(bg, vm.appearance.readText)
                window.setBackgroundDrawable(ColorDrawable(palette.bg))
                insets.isAppearanceLightNavigationBars = palette.isLight
            }
            NovelReaderApp(
                vm = vm,
                appVersion = version,
                onRequestPermission = ::requestStorageAccess,
                onFetch = { chapterTools.fetchNewChapters(vm.novel) },
                onDeleteChapters = { upTo -> chapterTools.deleteChapters(vm.novel, upTo) },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        // Also covers coming back from the "All files access" settings screen.
        val granted = hasStoragePermission()
        vm.onPermission(granted)
        // Copies the fetch / delete scripts for Termux into the Novel folder (a no-op when they are up to date).
        if (granted) Thread { try { chapterTools.deployScripts() } catch (e: Exception) { /* tried again next time */ } }.start()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) insets.hide(WindowInsetsCompat.Type.statusBars())
    }

    override fun onDestroy() {
        chapterTools.release()
        super.onDestroy()
    }

    /** Volume keys turn the page while reading, unless that is switched off or a menu is open (then they change the volume). */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val up = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP
        val down = event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        if ((up || down) && vm.hasPermission && vm.appearance.volumeScroll && !vm.menuOpen && !vm.libraryOpen) {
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
